package com.ecommerce.complaints.service;

import com.ecommerce.complaints.exception.BusinessException;
import com.ecommerce.complaints.model.dto.ComplaintDraftResult;
import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.entity.ComplaintResponse;
import com.ecommerce.complaints.model.enums.ResponseStatus;
import com.ecommerce.complaints.model.generate.ComplaintResponseVTO;
import com.ecommerce.complaints.repository.api.ComplaintRepository;
import com.ecommerce.complaints.repository.api.ComplaintResponseRepository;
import com.ecommerce.complaints.service.api.ComplaintResponseService;
import com.ecommerce.complaints.service.config.PromptAdapterConfig;
import com.ecommerce.complaints.service.mapper.ComplaintMapper;
import com.ecommerce.complaints.service.rag.RAGContextService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static com.ecommerce.complaints.model.error.ComplaintErrors.COMPLAINT_NOT_FOUND;
import static com.ecommerce.complaints.model.error.ComplaintErrors.RESPONSE_ALREADY_EXISTS;

@Service
@RequiredArgsConstructor
@Slf4j
public class ComplaintResponseServiceImpl implements ComplaintResponseService {

    private final ComplaintResponseRepository complaintResponseRepository;
    private final ComplaintMapper complaintMapper;
    private final ChatClient chatClient;
    private final PromptAdapterConfig promptAdapterConfig;
    private final RAGContextService ragContextService;
    private final ComplaintRepository complaintRepository;

    @Override
    @Transactional
    public ComplaintResponseVTO generateResponse(Long complaintId) {
        ComplaintResponse saved = createAndSaveResponse(complaintId);
        return complaintMapper.toVTO(saved);
    }

    @Override
    @Transactional
    public ComplaintDraftResult generateDraft(Long complaintId) {
        ComplaintResponse saved = createAndSaveResponse(complaintId);
        Complaint complaint = saved.getComplaint();
        return new ComplaintDraftResult(
                complaint.getId(),
                saved.getId(),
                complaint.getPriority(),
                saved.getConfidenceScore()
        );
    }

    private ComplaintResponse createAndSaveResponse(Long complaintId) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new BusinessException(COMPLAINT_NOT_FOUND, complaintId));

        if (complaintResponseRepository.existsByComplaintId(complaintId)) {
            throw new BusinessException(RESPONSE_ALREADY_EXISTS, complaintId);
        }

        String rewrittenQuery = ragContextService.rewriteQuery(complaint.getDescription());
        List<Document> policies = ragContextService.retrievePolicyContext(rewrittenQuery);
        List<Document> similarComplaints = ragContextService.retrieveSimilarComplaints(rewrittenQuery);
        String policiesContext = ragContextService.buildContextString(policies);
        String similarComplaintsContext = ragContextService.buildContextString(similarComplaints);

        ComplaintResponseVTO response = chatClient.prompt()
                .system(promptAdapterConfig.getResponsePrompt())
                .user(u -> u.text("""
                        <complaint id="{complaintId}" customer="{customerName}">
                          <subject>{complaintSubject}</subject>
                          <description>{complaintDescription}</description>
                        </complaint>

                        <policies>
                        {policiesContext}
                        </policies>

                        <similar_complaints>
                        {similarComplaintsContext}
                        </similar_complaints>
                        """)
                        .param("complaintId", complaint.getId())
                        .param("customerName", complaint.getCustomerName() != null ? complaint.getCustomerName() : "Customer")
                        .param("complaintSubject", complaint.getSubject() != null ? complaint.getSubject() : "")
                        .param("complaintDescription", complaint.getDescription() != null ? complaint.getDescription() : "")
                        .param("policiesContext", policiesContext != null ? policiesContext : "")
                        .param("similarComplaintsContext", similarComplaintsContext != null ? similarComplaintsContext : ""))
                .call()
                .entity(ComplaintResponseVTO.class);

        response.setComplaintId(complaint.getId());
        ComplaintResponse entity = complaintMapper.toEntity(response);
        entity.setComplaint(complaint);
        entity.setStatus(ResponseStatus.PENDING_APPROVAL);
        entity.setGeneratedAt(LocalDateTime.now());
        return complaintResponseRepository.save(entity);
    }
}
