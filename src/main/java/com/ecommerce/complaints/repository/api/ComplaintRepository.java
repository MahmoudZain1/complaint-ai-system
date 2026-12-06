package com.ecommerce.complaints.repository.api;

import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.enums.ComplaintCategory;
import com.ecommerce.complaints.model.enums.ComplaintStatus;
import com.ecommerce.complaints.model.enums.Priority;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ComplaintRepository {

    Complaint save(Complaint complaint);
    Complaint update(Complaint complaint);
    Optional<Complaint> findById(Long id);
    void delete (Long id);
    long count();
    Page<Complaint> findAll(ComplaintStatus status, ComplaintCategory category, Priority priority, Pageable pageable);
    List<Complaint> findRecentByCustomerIdExcluding(Long customerId, Long excludeComplaintId);
}
