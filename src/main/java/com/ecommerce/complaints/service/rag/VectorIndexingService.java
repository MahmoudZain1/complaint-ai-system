package com.ecommerce.complaints.service.rag;

import com.ecommerce.complaints.model.enums.DocumentSource;
import com.ecommerce.complaints.repository.api.VectorRepository;
import com.ecommerce.complaints.service.config.PoliciesAdapterConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class VectorIndexingService implements CommandLineRunner {

    private final VectorRepository vectorRepository;
    private final PoliciesAdapterConfig policiesAdapterConfig;
    private final JdbcTemplate jdbcTemplate;

    private static final int CHUNK_SIZE = 300;
    private static final int MIN_CHUNK_LENGTH = 50;
    private static final int MAX_NUM_CHUNKS = 50;
    private static final int MIN_CHUNK_SIZE_CHARS = 100;

    @Override
    public void run(String... args) {
        Integer existingPolicies = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public.vector_store WHERE metadata->>'source' = ?",
                Integer.class,
                DocumentSource.POLICY.getCode()
        );
        if (existingPolicies != null && existingPolicies > 0) {
            log.info("Policy documents already indexed ({} chunks); skipping.", existingPolicies);
            return;
        }

        List<Document> policyDocs = new ArrayList<>();
        policyDocs.addAll(readPolicy(policiesAdapterConfig.getDeliveryPolicy()));
        policyDocs.addAll(readPolicy(policiesAdapterConfig.getReturnPolicy()));

        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(CHUNK_SIZE)
                .withMinChunkLengthToEmbed(MIN_CHUNK_LENGTH)
                .withMaxNumChunks(MAX_NUM_CHUNKS)
                .withMinChunkSizeChars(MIN_CHUNK_SIZE_CHARS)
                .withKeepSeparator(true)
                .build();
        List<Document> chunks = splitter.apply(policyDocs);
        vectorRepository.add(chunks);
        log.info("Indexed {} policy document chunks into vector_store.", chunks.size());
    }

    private List<Document> readPolicy(Resource resource) {
        TextReader reader = new TextReader(resource);
        reader.getCustomMetadata().put("source", DocumentSource.POLICY.getCode());
        reader.getCustomMetadata().put("indexed_at", System.currentTimeMillis());
        return reader.read();
    }
}