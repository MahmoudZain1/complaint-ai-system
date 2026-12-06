package com.ecommerce.complaints.ai.workflow;

import com.ecommerce.complaints.exception.BusinessException;
import com.ecommerce.complaints.model.dto.ApprovalDecision;
import com.ecommerce.complaints.model.entity.ComplaintResponse;
import com.ecommerce.complaints.model.generate.ResponseApprovalDTO;
import com.ecommerce.complaints.model.generate.ResponseReviewVTO;
import com.ecommerce.complaints.repository.api.ComplaintResponseRepository;
import com.ecommerce.complaints.service.ResponseApprovalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.ResumeState;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import static com.ecommerce.complaints.model.error.ComplaintErrors.COMPLAINT_NOT_FOUND;

@Service
@RequiredArgsConstructor
@Slf4j
public class ComplaintWorkflowService {

    private static final String SESSION_PREFIX = "complaint-";
    private static final String RUN_PREFIX = "run-";
    private static final String AWAIT_APPROVAL_NODE = "await-approval";

    private final Agent<Long, ResponseReviewVTO> complaintWorkflowAgent;
    private final CheckpointStore checkpointStore;
    private final ComplaintResponseRepository responseRepository;
    private final ResponseApprovalService responseApprovalService;

    @Async
    public void startWorkflow(Long complaintId) {
        RunIdentification runId = runIdFor(complaintId);
        try {
            complaintWorkflowAgent.result(complaintId, runId);
        } catch (InteractionRequiredException ex) {
            log.info("Workflow paused for human approval: complaintId={}, prompt={}", complaintId, ex.getPayload());
        } catch (Exception ex) {
            checkpointStore.delete(runId);
            log.error("Complaint workflow failed for complaintId={}", complaintId, ex);
        }
    }

    public ResponseReviewVTO submitReview(ResponseApprovalDTO approval) {
        ComplaintResponse response = responseRepository.findById(approval.getResponseId())
                .orElseThrow(() -> new BusinessException(COMPLAINT_NOT_FOUND, approval.getResponseId()));

        Long complaintId = response.getComplaint().getId();
        RunIdentification runId = runIdFor(complaintId);

        ResumeState snapshot = checkpointStore.getLatestSnapshot(runId);
        while (snapshot != null && snapshot.hasChild()) {
            snapshot = snapshot.getChild();
        }

        if (snapshot != null && AWAIT_APPROVAL_NODE.equals(snapshot.getName())) {
            ApprovalDecision decision = new ApprovalDecision(
                    approval.getResponseId(),
                    approval.getAction(),
                    approval.getEditedResponse(),
                    approval.getRejectionReason()
            );
            return complaintWorkflowAgent.resumeResult(runId, decision).output();
        }

        return responseApprovalService.reviewResponse(approval);
    }

    public static RunIdentification runIdFor(Long complaintId) {
        return new RunIdentification(SESSION_PREFIX + complaintId, RUN_PREFIX + complaintId);
    }
}
