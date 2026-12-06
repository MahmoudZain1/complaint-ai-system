package com.ecommerce.complaints.model.dto;

import com.ecommerce.complaints.model.generate.ResponseApprovalDTO;

public record ApprovalDecision(Long responseId, ResponseApprovalDTO.ActionEnum action, String editedResponse, String rejectionReason) {
}
