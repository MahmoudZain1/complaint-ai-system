package com.ecommerce.complaints.service.api;

import com.ecommerce.complaints.model.dto.ComplaintSearchRequest;
import com.ecommerce.complaints.model.enums.ComplaintStatus;
import com.ecommerce.complaints.model.generate.*;

import java.util.List;

public interface ComplaintService {

    ComplaintVTO createComplaint(ComplaintCreateDTO complaintCreateDTO);
    ComplaintVTO getComplaintById(Long id);
    ComplaintVTO updateComplaint(Long id, ComplaintUpdateDTO complaintUpdateDTO);
    ComplaintVTO updateComplaintStatus(Long id, ComplaintStatus status);
    void deleteComplaint(Long id);
    ComplaintListVTO listComplaints(ComplaintSearchRequest request);
    List<ComplaintVTO> getCustomerComplaintHistory(Long complaintId);

}
