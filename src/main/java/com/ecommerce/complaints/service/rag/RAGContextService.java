package com.ecommerce.complaints.service.rag;

import com.ecommerce.complaints.model.enums.DocumentSource;
import com.ecommerce.complaints.repository.api.VectorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RAGContextService {

    private static final int POLICY_TOP_K = 7;
    private static final int COMPLAINT_TOP_K = 3;

    private final VectorRepository vectorRepository;
    private final QueryTransformer queryTransformer;

    public String rewriteQuery(String complaintText) {
        return queryTransformer.transform(new Query(complaintText)).text();
    }

    public List<Document> retrievePolicyContext(String query) {
        return vectorRepository.searchBySource(query, DocumentSource.POLICY, POLICY_TOP_K);
    }

    public List<Document> retrieveSimilarComplaints(String query) {
        return vectorRepository.searchBySource(query, DocumentSource.COMPLAINT, COMPLAINT_TOP_K);
    }

    public String buildContextString(List<Document> documents) {
        StringBuilder context = new StringBuilder();

        for (int i = 0; i < documents.size(); i++) {
            Document doc = documents.get(i);
            context.append(String.format("[Document %d]\n", i + 1));

            if (doc.getMetadata().containsKey("source")) {
                context.append("Source: ")
                        .append(doc.getMetadata().get("source"))
                        .append("\n");
            }
            if (doc.getText() != null) {
                context.append(doc.getText()).append("\n\n");
            } else if (doc.getMedia() != null) {
                context.append("[Media: ").append(doc.getMedia().getMimeType()).append("]\n\n");
            }
            context.append("---\n\n");
        }

        return context.toString();
    }

    public String getPolicyContextForResponse(String complaintText) {
        String rewritten = rewriteQuery(complaintText);
        return buildContextString(retrievePolicyContext(rewritten));
    }
}