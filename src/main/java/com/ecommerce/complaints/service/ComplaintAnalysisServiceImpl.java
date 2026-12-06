package com.ecommerce.complaints.service;

import com.ecommerce.complaints.exception.BusinessException;
import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.error.ComplaintErrors;
import com.ecommerce.complaints.model.generate.ComplaintAnalysisVTO;
import com.ecommerce.complaints.repository.api.ComplaintRepository;
import com.ecommerce.complaints.service.api.ComplaintAnalysisService;
import com.ecommerce.complaints.service.config.PromptAdapterConfig;
import com.ecommerce.complaints.service.rag.RAGContextService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static com.ecommerce.complaints.model.error.ComplaintErrors.COMPLAINT_NOT_FOUND;

@Service
@RequiredArgsConstructor
@Slf4j
public class ComplaintAnalysisServiceImpl implements ComplaintAnalysisService {

    private final PromptAdapterConfig promptAdapterConfig;
    private final JsonMapper jsonMapper;
    private final RAGContextService ragContextService;
    private final ComplaintRepository complaintRepository;
    private final ChatClient chatClient;

    @Override
    @Transactional
    public ComplaintAnalysisVTO analyzeComplaintById(Long complaintId) throws IOException {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new BusinessException(COMPLAINT_NOT_FOUND, complaintId));
        ComplaintAnalysisVTO analysis = analyzeComplaint(complaint);
        updateComplaintWithAnalysis(complaint, analysis);
        complaintRepository.update(complaint);
        return analysis;
    }

    @Override
    public void processAiAnalysis(Long complaintId, String content) throws IOException {
        analyzeComplaintById(complaintId);
    }

    @Override
    public ComplaintAnalysisVTO analyzeComplaint(Complaint complaint) {
        String policyContext = ragContextService.getPolicyContextForResponse(complaint.getDescription());

        try {
            ComplaintAnalysisVTO analysis = chatClient.prompt()
                    .system(promptAdapterConfig.getAnalysisTemplate())
                    .user(u -> u.text("""
                            <complaint>
                              <subject>{subject}</subject>
                              <description>{content}</description>
                            </complaint>

                            <policies>
                            {policyContext}
                            </policies>
                            """)
                            .param("subject", complaint.getSubject() != null ? complaint.getSubject() : "")
                            .param("content", complaint.getDescription() != null ? complaint.getDescription() : "")
                            .param("policyContext", policyContext != null ? policyContext : ""))
                    .call()
                    .entity(ComplaintAnalysisVTO.class);

            analysis.setComplaintId(complaint.getId());
            analysis.setAnalyzedAt(LocalDateTime.now());
            return analysis;
        } catch (Exception e) {
            log.error("AI analysis failed for complaint {}", complaint.getId(), e);
            throw new BusinessException(ComplaintErrors.AI_ANALYSIS_FAILED, e.getMessage());
        }
    }

    private void updateComplaintWithAnalysis(Complaint complaint, ComplaintAnalysisVTO analysis) {
        complaint.setCategory(analysis.getCategory());
        complaint.setSentiment(analysis.getSentiment());
        complaint.setPriority(analysis.getPriority());
        complaint.setAiAnalysis(jsonMapper.writeValueAsString(analysis));
    }
}