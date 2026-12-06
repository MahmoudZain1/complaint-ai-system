package com.ecommerce.complaints.model.dto;

import com.ecommerce.complaints.model.enums.Priority;

public record ComplaintDraftResult(Long complaintId, Long responseId, Priority priority, Double confidenceScore) {
}
