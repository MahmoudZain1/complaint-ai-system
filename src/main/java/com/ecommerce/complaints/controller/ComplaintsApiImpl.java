package com.ecommerce.complaints.controller;

import com.ecommerce.complaints.ai.workflow.ComplaintWorkflowService;
import com.ecommerce.complaints.controller.api.ComplaintsApi;
import com.ecommerce.complaints.model.dto.ComplaintSearchRequest;
import com.ecommerce.complaints.model.enums.ComplaintCategory;
import com.ecommerce.complaints.model.enums.ComplaintStatus;
import com.ecommerce.complaints.model.enums.Priority;
import com.ecommerce.complaints.model.generate.*;
import com.ecommerce.complaints.service.api.ComplaintService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequiredArgsConstructor
public class ComplaintsApiImpl implements ComplaintsApi {


    private final ComplaintService complaintService;
    private final ComplaintWorkflowService complaintWorkflowService;

    @Override
    public ResponseEntity<ComplaintVTO> createComplaint(ComplaintCreateDTO dto) {
        ComplaintVTO created = complaintService.createComplaint(dto);
        complaintWorkflowService.startWorkflow(created.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<Void> deleteComplaint(Long id) {
        complaintService.deleteComplaint(id);
        return ResponseEntity.noContent().build();
    }


    @Override
    public ResponseEntity<ComplaintVTO> updateComplaint(Long id, ComplaintUpdateDTO dto) {
        ComplaintVTO updated = complaintService.updateComplaint(id, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<ComplaintVTO> updateComplaintStatus(Long id, UpdateComplaintStatusRequest updateComplaintStatusRequest) {
        ComplaintVTO updated = complaintService.updateComplaintStatus(id, updateComplaintStatusRequest.getStatus());
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<ComplaintVTO> getComplaintById(Long id) {
        return ResponseEntity.ok().body(complaintService.getComplaintById(id));
    }

    @Override
    public ResponseEntity<ComplaintListVTO> listComplaints(ComplaintStatus status, ComplaintCategory category, Priority priority, Long page, Long size, String sortBy, String sortDirection) {
        ComplaintSearchRequest request = new ComplaintSearchRequest(
                status, category, priority, Math.toIntExact(page), Math.toIntExact(size), sortBy, sortDirection
        );
        ComplaintListVTO result = complaintService.listComplaints(request);
        return ResponseEntity.ok(result);
    }


}
