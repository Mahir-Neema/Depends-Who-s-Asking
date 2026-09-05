package com.securerag.ai;

import com.securerag.config.GeminiProperties;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Calls Google Gemini generateContent via REST.
 * Uses Maps for request body to control JSON field names (snake_case).
 */
public class GeminiLlmClient implements LlmClient {

    private final RestClient rest;
    private final String model;
    private final String apiKey;

    public GeminiLlmClient(GeminiProperties props, RestClient.Builder builder) {
        this.rest = builder
                .baseUrl(props.baseUrl())
                .build();
        this.model = props.chatModel();
        this.apiKey = props.apiKey();
    }

    @Override
    @SuppressWarnings("unchecked")
    public String complete(String systemPrompt, String userMessage) {
        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", userMessage)))),
                "system_instruction", Map.of(
                        "parts", List.of(Map.of("text", systemPrompt))),
                "generationConfig", Map.of("temperature", 0.0));

        Map<?, ?> response = rest.post()
                .uri("/v1beta/models/" + model + ":generateContent?key=" + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        // Navigate: response.candidates[0].content.parts[0].text
        List<?> candidates = (List<?>) response.get("candidates");
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalStateException("Gemini returned no candidates: " + response);
        }
        Map<?, ?> candidate = (Map<?, ?>) candidates.get(0);
        Map<?, ?> content = (Map<?, ?>) candidate.get("content");
        List<?> parts = (List<?>) content.get("parts");
        Map<?, ?> firstPart = (Map<?, ?>) parts.get(0);
        return (String) firstPart.get("text");
    }
}
