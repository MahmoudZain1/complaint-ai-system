package com.ecommerce.complaints.service;

import com.ecommerce.complaints.config.aspect.annotation.LogClass;
import com.ecommerce.complaints.exception.BusinessException;
import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.entity.ComplaintResponse;
import com.ecommerce.complaints.model.entity.User;
import com.ecommerce.complaints.model.enums.ComplaintStatus;
import com.ecommerce.complaints.model.enums.Priority;
import com.ecommerce.complaints.model.enums.ResponseStatus;
import com.ecommerce.complaints.model.error.ResponseErrors;
import com.ecommerce.complaints.model.generate.ResponseApprovalDTO;
import com.ecommerce.complaints.model.generate.ResponseReviewVTO;
import com.ecommerce.complaints.repository.api.ComplaintRepository;
import com.ecommerce.complaints.repository.api.ComplaintResponseRepository;
import com.ecommerce.complaints.repository.api.UserRepository;
import com.ecommerce.complaints.service.mapper.ResponseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static com.ecommerce.complaints.model.error.ComplaintErrors.COMPLAINT_NOT_FOUND;
import static com.ecommerce.complaints.model.error.UserErrors.INVALID_CREDENTIALS;

@Service
@RequiredArgsConstructor
@LogClass
public class ResponseApprovalService {

    private static final double AUTO_APPROVE_CONFIDENCE = 0.85;

    private final ComplaintResponseRepository responseRepository;
    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;
    private final EmailNotificationService emailService;
    private final ResponseMapper responseMapper;

    public boolean shouldAutoApprove(Priority priority, Double confidence) {
        if (confidence == null) {
            return false;
        }
        return (priority == Priority.LOW || priority == Priority.MEDIUM)
                && confidence >= AUTO_APPROVE_CONFIDENCE;
    }

    @Transactional
    public ResponseReviewVTO autoApproveAndSend(Long responseId) {
        ComplaintResponse response = responseRepository.findById(responseId)
                .orElseThrow(() -> new BusinessException(COMPLAINT_NOT_FOUND, responseId));

        Complaint complaint = response.getComplaint();
        complaint.setStatus(ComplaintStatus.RESOLVED);
        complaintRepository.update(complaint);

        emailService.sendComplaintResponse(complaint.getCustomerEmail(),
                complaint.getSubject(), response.getGeneratedResponse());

        response.setAutoApproved(true);
        response.setStatus(ResponseStatus.SENT);
        response.setSentAt(LocalDateTime.now());
        ComplaintResponse saved = responseRepository.save(response);
        return responseMapper.toReviewVTO(saved);
    }

    @Transactional
    public void markPendingReviewAndNotify(Long responseId) {
        ComplaintResponse response = responseRepository.findById(responseId)
                .orElseThrow(() -> new BusinessException(COMPLAINT_NOT_FOUND, responseId));

        Complaint complaint = response.getComplaint();
        complaint.setStatus(ComplaintStatus.PENDING_REVIEW);
        complaintRepository.update(complaint);

        response.setStatus(ResponseStatus.PENDING_APPROVAL);
        responseRepository.save(response);

        emailService.notifyEmployeesOfPendingApproval(complaint.getSubject(), complaint.getId());
        emailService.notifyCustomerUnderReview(complaint.getCustomerEmail(), complaint.getSubject());
    }

    public List<ResponseReviewVTO> getPendingApprovals() {
        return responseRepository.findPendingApprovals().stream()
                .map(responseMapper::toReviewVTO)
                .toList();
    }

    public long getPendingApprovalsCount() {
        return responseRepository.countByStatus(ResponseStatus.PENDING_APPROVAL);
    }

    @Transactional
    public ResponseReviewVTO reviewResponse(ResponseApprovalDTO approval) {
        ComplaintResponse response = responseRepository.findById(approval.getResponseId())
                .orElseThrow(() -> new BusinessException(COMPLAINT_NOT_FOUND, approval.getResponseId()));

        if (response.getStatus() != ResponseStatus.PENDING_APPROVAL) {
            throw new BusinessException(ResponseErrors.INVALID_RESPONSE_STATUS);
        }
        if (approval.getAction() == null) {
            throw new BusinessException(ResponseErrors.INVALID_ACTION);
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new BusinessException(INVALID_CREDENTIALS);
        }
        User reviewer = userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new BusinessException(INVALID_CREDENTIALS));

        Complaint complaint = response.getComplaint();
        LocalDateTime now = LocalDateTime.now();
        response.setReviewedBy(reviewer);
        response.setReviewedAt(now);

        switch (approval.getAction()) {
            case APPROVE -> {
                complaint.setStatus(ComplaintStatus.RESOLVED);
                emailService.sendComplaintResponse(complaint.getCustomerEmail(), complaint.getSubject(), response.getGeneratedResponse());
                response.setStatus(ResponseStatus.SENT);
                response.setSentAt(now);
            }
            case EDIT -> {
                String edited = approval.getEditedResponse();
                if (edited == null || edited.trim().isEmpty()) {
                    throw new BusinessException(ResponseErrors.EMPTY_EDITED_RESPONSE);
                }
                complaint.setStatus(ComplaintStatus.RESOLVED);
                response.setEditedResponse(edited);
                emailService.sendComplaintResponse(complaint.getCustomerEmail(), complaint.getSubject(), edited);
                response.setStatus(ResponseStatus.SENT);
                response.setSentAt(now);
            }
            case REJECT -> {
                String reason = approval.getRejectionReason();
                if (reason == null || reason.trim().isEmpty()) {
                    throw new BusinessException(ResponseErrors.REJECTION_REASON_REQUIRED);
                }
                complaint.setStatus(ComplaintStatus.REJECTED);
                response.setStatus(ResponseStatus.REJECTED);
                response.setRejectionReason(reason);
            }
        }
        complaintRepository.update(complaint);
        ComplaintResponse saved = responseRepository.save(response);
        return responseMapper.toReviewVTO(saved);
    }
}