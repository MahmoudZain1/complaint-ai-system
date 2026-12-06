package com.ecommerce.complaints.controller;

import com.ecommerce.complaints.controller.api.AiAnalysisApi;
import com.ecommerce.complaints.exception.BusinessException;
import com.ecommerce.complaints.model.error.ComplaintErrors;
import com.ecommerce.complaints.model.generate.*;
import com.ecommerce.complaints.service.api.ComplaintAnalysisService;
import com.ecommerce.complaints.service.api.ComplaintResponseService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequiredArgsConstructor
public class AiAnalysisApiImpl implements AiAnalysisApi {

    private final ComplaintAnalysisService complaintAnalysisService;
    private final ComplaintResponseService complaintResponseService;

    @Override
    public ResponseEntity<ComplaintAnalysisVTO> analyzeComplaint(Long id) {
        try {
            return ResponseEntity.ok(complaintAnalysisService.analyzeComplaintById(id));
        } catch (IOException e) {
            throw new BusinessException(ComplaintErrors.AI_ANALYSIS_FAILED, e.getMessage());
        }
    }

    @Override
    public ResponseEntity<ComplaintResponseVTO> generateResponse(Long id, ResponseGenerationRequestDTO responseGenerationRequestDTO) {
        return ResponseEntity.ok().body(complaintResponseService.generateResponse(id));
    }
}
