package com.securerag.ai;

import com.securerag.config.OpenAiProperties;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

public class OpenAiLlmClient implements LlmClient {

    private final RestClient rest;
    private final String model;

    public OpenAiLlmClient(OpenAiProperties props, RestClient.Builder builder) {
        this.rest = builder
                .baseUrl(props.baseUrl())
                .defaultHeader("Authorization", "Bearer " + props.apiKey())
                .build();
        this.model = props.chatModel();
    }

    record ChatMessage(String role, String content) {}
    record ChatRequest(String model, List<ChatMessage> messages, double temperature) {}
    record Choice(ChatMessage message) {}
    record ChatResponse(List<Choice> choices) {}

    @Override
    public String complete(String systemPrompt, String userMessage) {
        ChatResponse response = rest.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ChatRequest(model, List.of(
                        new ChatMessage("system", systemPrompt),
                        new ChatMessage("user", userMessage)), 0.0))
                .retrieve()
                .body(ChatResponse.class);
        return response.choices().get(0).message().content();
    }
}
