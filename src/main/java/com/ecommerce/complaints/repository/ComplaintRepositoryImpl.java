package com.ecommerce.complaints.repository;

import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.enums.ComplaintCategory;
import com.ecommerce.complaints.model.enums.ComplaintStatus;
import com.ecommerce.complaints.model.enums.Priority;
import com.ecommerce.complaints.repository.api.ComplaintRepository;
import com.ecommerce.complaints.repository.jpa.ComplaintJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ComplaintRepositoryImpl implements ComplaintRepository {

    private final ComplaintJpaRepository jpaRepository;


    @Override
    public Complaint save(Complaint complaint) {
        if (complaint.getStatus() == null) {
            complaint.setStatus(ComplaintStatus.NEW);
        }
        return jpaRepository.save(complaint);
    }

    @Override
    public Complaint update(Complaint complaint) {
        return jpaRepository.save(complaint);
    }

    @Override
    public Optional<Complaint> findById(Long id) {return jpaRepository.findById(id);}

    @Override
    public void delete(Long id) {jpaRepository.deleteById(id);}

    @Override
    public long count() {return jpaRepository.count();}


    @Override
    public Page<Complaint> findAll(ComplaintStatus status, ComplaintCategory category,
                                   Priority priority, Pageable pageable) {
        Specification<Complaint> spec = ComplaintSpecs.filtered(status, category, priority);
        return jpaRepository.findAll(spec, pageable);
    }

    @Override
    public List<Complaint> findRecentByCustomerIdExcluding(Long customerId, Long excludeComplaintId) {
        return jpaRepository.findTop5ByCustomerIdAndIdNotOrderByCreatedAtDesc(customerId, excludeComplaintId);
    }
}
