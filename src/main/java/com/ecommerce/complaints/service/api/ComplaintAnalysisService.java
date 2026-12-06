package com.ecommerce.complaints.service.api;

import com.ecommerce.complaints.model.entity.Complaint;
import com.ecommerce.complaints.model.generate.ComplaintAnalysisVTO;

import java.io.IOException;

public interface ComplaintAnalysisService {

    ComplaintAnalysisVTO analyzeComplaint(Complaint complaint) throws IOException;
    ComplaintAnalysisVTO analyzeComplaintById(Long complaintId) throws IOException;
    void processAiAnalysis(Long complaintId, String content) throws IOException;

}
