package com.ecommerce.complaints.ai;

import com.ecommerce.complaints.ai.workflow.ComplaintWorkflowConfig;
import com.ecommerce.complaints.ai.workflow.ComplaintWorkflowService;
import com.ecommerce.complaints.model.dto.ComplaintDraftResult;
import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.entity.ComplaintResponse;
import com.ecommerce.complaints.model.enums.Priority;
import com.ecommerce.complaints.model.enums.ResponseStatus;
import com.ecommerce.complaints.model.generate.ResponseApprovalDTO;
import com.ecommerce.complaints.model.generate.ResponseReviewVTO;
import com.ecommerce.complaints.repository.api.ComplaintResponseRepository;
import com.ecommerce.complaints.service.ResponseApprovalService;
import com.ecommerce.complaints.service.api.ComplaintAnalysisService;
import com.ecommerce.complaints.service.api.ComplaintResponseService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.checkpoint.FileCheckpointStore;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Complaint Workflow GraphAgent Tests")
class ComplaintWorkflowAgentTest {

    @TempDir
    Path checkpointsDir;

    @Mock
    private ComplaintAnalysisService analysisService;
    @Mock
    private ComplaintResponseService responseService;
    @Mock
    private ResponseApprovalService approvalService;
    @Mock
    private ComplaintResponseRepository responseRepository;

    private final ComplaintWorkflowConfig workflowConfig = new ComplaintWorkflowConfig();

    @Test
    void workflow_shouldAutoApproveWithoutInterrupt_whenEligible() throws Exception {
        Long complaintId = 10L;
        Long responseId = 101L;
        CheckpointStore checkpointStore = new FileCheckpointStore(checkpointsDir.toFile());
        Agent<Long, ResponseReviewVTO> agent = buildAgent(checkpointStore);

        ComplaintDraftResult draft = new ComplaintDraftResult(complaintId, responseId, Priority.LOW, 0.92);
        ResponseReviewVTO expected = ResponseReviewVTO.builder()
                .id(responseId)
                .complaintId(complaintId)
                .status(ResponseStatus.SENT)
                .build();

        when(responseService.generateDraft(complaintId)).thenReturn(draft);
        when(approvalService.shouldAutoApprove(Priority.LOW, 0.92)).thenReturn(true);
        when(approvalService.autoApproveAndSend(responseId)).thenReturn(expected);

        RunIdentification runId = ComplaintWorkflowService.runIdFor(complaintId);
        ResponseReviewVTO actual = agent.result(complaintId, runId).output();

        assertThat(actual).isEqualTo(expected);
        verify(analysisService, times(1)).processAiAnalysis(complaintId, null);
        verify(responseService, times(1)).generateDraft(complaintId);
        verify(approvalService, times(1)).autoApproveAndSend(responseId);
        verify(approvalService, never()).markPendingReviewAndNotify(any());
    }

    @Test
    void workflow_shouldPauseForHumanApproval_andResumeAfterSimulatedRestart() throws Exception {
        Long complaintId = 20L;
        Long responseId = 202L;
        CheckpointStore checkpointStore = new FileCheckpointStore(checkpointsDir.toFile());
        RunIdentification runId = ComplaintWorkflowService.runIdFor(complaintId);

        ComplaintDraftResult draft = new ComplaintDraftResult(complaintId, responseId, Priority.HIGH, 0.70);
        when(responseService.generateDraft(complaintId)).thenReturn(draft);
        when(approvalService.shouldAutoApprove(Priority.HIGH, 0.70)).thenReturn(false);

        Agent<Long, ResponseReviewVTO> initialAgent = buildAgent(checkpointStore);
        InteractionRequiredException interruption = assertThatExceptionOfType(InteractionRequiredException.class)
                .isThrownBy(() -> initialAgent.result(complaintId, runId).output())
                .actual();

        assertThat(interruption.getPayload())
                .isEqualTo("Approval required for complaint #20 (response #202)");
        assertThat(checkpointStore.getLatestSnapshot(runId)).isNotNull();

        Agent<Long, ResponseReviewVTO> restartedAgent = buildAgent(checkpointStore);
        ComplaintWorkflowService workflowService = new ComplaintWorkflowService(
                restartedAgent, checkpointStore, responseRepository, approvalService);

        Complaint complaint = Complaint.builder().id(complaintId).build();
        ComplaintResponse pendingResponse = new ComplaintResponse();
        pendingResponse.setId(responseId);
        pendingResponse.setComplaint(complaint);

        ResponseApprovalDTO managerDecision = ResponseApprovalDTO.builder()
                .responseId(responseId)
                .action(ResponseApprovalDTO.ActionEnum.APPROVE)
                .build();
        ResponseReviewVTO approvedVto = ResponseReviewVTO.builder()
                .id(responseId)
                .complaintId(complaintId)
                .status(ResponseStatus.SENT)
                .build();

        when(responseRepository.findById(responseId)).thenReturn(Optional.of(pendingResponse));
        when(approvalService.reviewResponse(eq(managerDecision))).thenReturn(approvedVto);

        ResponseReviewVTO resumedResult = workflowService.submitReview(managerDecision);

        assertThat(resumedResult).isEqualTo(approvedVto);
        verify(analysisService, times(1)).processAiAnalysis(complaintId, null);
        verify(responseService, times(1)).generateDraft(complaintId);
        verify(approvalService, times(1)).markPendingReviewAndNotify(responseId);
        verify(approvalService, times(1)).reviewResponse(managerDecision);
    }

    @Test
    void workflow_shouldNotReRunAnalysis_whenRetryingAfterMidGraphCrash() throws Exception {
        Long complaintId = 30L;
        Long responseId = 303L;
        CheckpointStore checkpointStore = new FileCheckpointStore(checkpointsDir.toFile());
        RunIdentification runId = ComplaintWorkflowService.runIdFor(complaintId);

        AtomicBoolean failOnce = new AtomicBoolean(true);
        ComplaintDraftResult draft = new ComplaintDraftResult(complaintId, responseId, Priority.LOW, 0.95);
        ResponseReviewVTO expected = ResponseReviewVTO.builder()
                .id(responseId)
                .complaintId(complaintId)
                .status(ResponseStatus.SENT)
                .build();

        when(responseService.generateDraft(complaintId)).thenAnswer(inv -> {
            if (failOnce.getAndSet(false)) {
                throw new IllegalStateException("Transient AI timeout");
            }
            return draft;
        });
        when(approvalService.shouldAutoApprove(Priority.LOW, 0.95)).thenReturn(true);
        when(approvalService.autoApproveAndSend(responseId)).thenReturn(expected);

        Agent<Long, ResponseReviewVTO> agent = buildAgent(checkpointStore);
        assertThatExceptionOfType(RunException.class)
                .isThrownBy(() -> agent.result(complaintId, runId).output())
                .withStackTraceContaining("Transient AI timeout");

        ResponseReviewVTO recovered = agent.result(complaintId, runId).output();

        assertThat(recovered).isEqualTo(expected);
        verify(analysisService, times(1)).processAiAnalysis(complaintId, null);
        verify(responseService, times(2)).generateDraft(complaintId);
    }

    private Agent<Long, ResponseReviewVTO> buildAgent(CheckpointStore checkpointStore) {
        return workflowConfig.complaintWorkflowAgent(
                analysisService, responseService, approvalService, checkpointStore);
    }
}
