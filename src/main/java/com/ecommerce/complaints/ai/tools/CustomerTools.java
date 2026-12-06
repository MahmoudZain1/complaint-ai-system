package com.ecommerce.complaints.ai.tools;

import com.ecommerce.complaints.model.generate.ComplaintVTO;
import com.ecommerce.complaints.service.api.ComplaintService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class CustomerTools {

    private final ComplaintService complaintService;

    @Tool(
            name = "getCustomerComplaintHistory",
            description = "Get recent previous complaints for the same customer to check for repeat issues"
    )
    public List<ComplaintVTO> getCustomerComplaintHistory(@ToolParam(description = "Current complaint ID") Long complaintId) {
        return complaintService.getCustomerComplaintHistory(complaintId);
    }
}
