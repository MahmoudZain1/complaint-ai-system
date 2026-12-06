package com.ecommerce.complaints.ai.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.core.Ordered;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class SensitiveWordsAdvisor implements CallAdvisor {

    private final Set<String> sensitiveWords;
    private final String rejectionMessage;

    public SensitiveWordsAdvisor(Set<String> sensitiveWords, String rejectionMessage) {
        this.sensitiveWords = sensitiveWords.stream()
                .map(String::toLowerCase)
                .collect(Collectors.toSet());
        this.rejectionMessage = rejectionMessage;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain chain) {
        UserMessage userMessage = chatClientRequest.prompt().getUserMessage();
        String userText = userMessage != null ? userMessage.getText() : null;
        if (userText != null) {
            String lowerCaseUserText = userText.toLowerCase();
            boolean containsSensitiveWord = sensitiveWords.stream()
                    .anyMatch(lowerCaseUserText::contains);

            if (containsSensitiveWord) {
                ChatResponse chatResponse = new ChatResponse(
                        List.of(new Generation(new AssistantMessage(rejectionMessage)))
                );
                return ChatClientResponse.builder()
                        .chatResponse(chatResponse)
                        .context(Map.of())
                        .build();
            }
        }
        return chain.nextCall(chatClientRequest);
    }

    @Override
    public String getName() {
        return "SensitiveWordsAdvisor";
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
