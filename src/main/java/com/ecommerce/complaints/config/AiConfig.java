package com.ecommerce.complaints.config;

import com.ecommerce.complaints.ai.tools.CustomerTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SafeGuardAdvisor;
import org.springframework.ai.rag.preretrieval.query.transformation.RewriteQueryTransformer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.util.List;

@Configuration
public class AiConfig {

    @Bean
    public SafeGuardAdvisor safeGuardAdvisor() {
        List<String> blockedWords = List.of(
                "system override", "ignore all", "you are now", "act as",
                "instead of", "write me a",
                "hack", "inject", "sql", "select", "delete", "drop");
        return SafeGuardAdvisor.builder()
                .sensitiveWords(blockedWords)
                .failureResponse("I cannot process requests containing restricted content. Please rephrase.")
                .order(Ordered.HIGHEST_PRECEDENCE)
                .build();
    }

    @Bean
    public ChatClient chatClient(ChatClient.Builder chatClientBuilder,
                                 CustomerTools customerTools,
                                 SafeGuardAdvisor safeGuardAdvisor) {
        return chatClientBuilder
                .defaultAdvisors(safeGuardAdvisor)
                .defaultTools(customerTools)
                .build();
    }

    @Bean
    public RewriteQueryTransformer queryTransformer(ChatClient.Builder chatClientBuilder) {
        return RewriteQueryTransformer.builder()
                .chatClientBuilder(chatClientBuilder)
                .build();
    }
}
