package com.ecommerce.complaints.ai.workflow;

import com.ecommerce.complaints.model.dto.ApprovalDecision;
import com.ecommerce.complaints.model.dto.ComplaintDraftResult;
import com.ecommerce.complaints.model.generate.ResponseApprovalDTO;
import com.ecommerce.complaints.model.generate.ResponseReviewVTO;
import com.ecommerce.complaints.service.ResponseApprovalService;
import com.ecommerce.complaints.service.api.ComplaintAnalysisService;
import com.ecommerce.complaints.service.api.ComplaintResponseService;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.checkpoint.CheckpointFeature;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.UncheckedIOException;

@Configuration
public class ComplaintWorkflowConfig {

    @Bean
    public Agent<Long, ResponseReviewVTO> complaintWorkflowAgent(ComplaintAnalysisService complaintAnalysisService, ComplaintResponseService complaintResponseService, ResponseApprovalService responseApprovalService, CheckpointStore checkpointStore) {

        Node<Long, Long> analyze = AgentNodes.builder("analyze")
                .inputType(Long.class)
                .outputType(Long.class)
                .action(complaintId -> {
                    try {
                        complaintAnalysisService.processAiAnalysis(complaintId, null);
                        return complaintId;
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                })
                .build();

        Node<Long, ComplaintDraftResult> generateResponse = AgentNodes.builder("generate-response")
                .inputType(Long.class)
                .outputType(ComplaintDraftResult.class)
                .action(complaintResponseService::generateDraft)
                .build();

        Node<ComplaintDraftResult, ResponseReviewVTO> autoApprove = AgentNodes.builder("auto-approve")
                .inputType(ComplaintDraftResult.class)
                .outputType(ResponseReviewVTO.class)
                .action(draft -> responseApprovalService.autoApproveAndSend(draft.responseId()))
                .build();

        Node<ComplaintDraftResult, ComplaintDraftResult> notifyPending = AgentNodes.builder("notify-pending")
                .inputType(ComplaintDraftResult.class)
                .outputType(ComplaintDraftResult.class)
                .action(draft -> {
                    responseApprovalService.markPendingReviewAndNotify(draft.responseId());
                    return draft;
                })
                .build();

        Node<ComplaintDraftResult, ApprovalDecision> awaitApproval = AgentNodes.interrupt(
                "await-approval",
                ComplaintDraftResult.class,
                ApprovalDecision.class,
                draft -> "Approval required for complaint #" + draft.complaintId()
                        + " (response #" + draft.responseId() + ")"
        );

        Node<ApprovalDecision, ResponseReviewVTO> finalizeReview = AgentNodes.builder("finalize-review")
                .inputType(ApprovalDecision.class)
                .outputType(ResponseReviewVTO.class)
                .action(decision -> responseApprovalService.reviewResponse(ResponseApprovalDTO.builder()
                        .responseId(decision.responseId())
                        .action(decision.action())
                        .editedResponse(decision.editedResponse())
                        .rejectionReason(decision.rejectionReason())
                        .build()))
                .build();

        Graph<Long, ResponseReviewVTO> graph = Graph.builder()
                .inputType(Long.class)
                .outputType(ResponseReviewVTO.class)
                .build(g -> g
                        .edge(g.start, analyze)
                        .edge(analyze, generateResponse)
                        .conditionalEdge(generateResponse, autoApprove,
                                draft -> responseApprovalService.shouldAutoApprove(
                                        draft.priority(), draft.confidenceScore()))
                        .edge(autoApprove, g.end)
                        .conditionalEdge(generateResponse, notifyPending,
                                draft -> !responseApprovalService.shouldAutoApprove(
                                        draft.priority(), draft.confidenceScore()))
                        .edge(notifyPending, awaitApproval)
                        .edge(awaitApproval, finalizeReview)
                        .edge(finalizeReview, g.end));

        return GraphAgent.builder(graph)
                .enable(new CheckpointFeature(checkpointStore))
                .build();
    }
}
