package com.securerag.ai;

import com.securerag.config.GeminiProperties;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Calls Google Gemini embedContent via REST.
 * Requests 768-dimensional vectors via outputDimensionality.
 */
public class GeminiEmbeddingClient implements EmbeddingClient {

    private static final int DIM = 768;

    private final RestClient rest;
    private final String model;
    private final String apiKey;

    public GeminiEmbeddingClient(GeminiProperties props, RestClient.Builder builder) {
        this.rest = builder
                .baseUrl(props.baseUrl())
                .build();
        this.model = props.embeddingModel();
        this.apiKey = props.apiKey();
    }

    record Content(List<Part> parts) {}
    record Part(String text) {}
    record EmbedContentRequest(Content content, String model, int outputDimensionality) {}
    record EmbeddingValues(float[] values) {}
    record EmbedContentResponse(EmbeddingValues embedding) {}

    @Override
    public List<float[]> embed(List<String> texts) {
        return texts.stream().map(this::embedSingle).toList();
    }

    private float[] embedSingle(String text) {
        EmbedContentResponse response = rest.post()
                .uri("/v1beta/models/" + model + ":embedContent?key=" + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmbedContentRequest(
                        new Content(List.of(new Part(text))),
                        "models/" + model,
                        DIM))
                .retrieve()
                .body(EmbedContentResponse.class);
        return response.embedding().values();
    }
}
