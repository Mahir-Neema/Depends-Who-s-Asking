package com.securerag.ai;

import com.securerag.config.OpenAiProperties;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

public class OpenAiEmbeddingClient implements EmbeddingClient {

    private final RestClient rest;
    private final String model;

    public OpenAiEmbeddingClient(OpenAiProperties props, RestClient.Builder builder) {
        this.rest = builder
                .baseUrl(props.baseUrl())
                .defaultHeader("Authorization", "Bearer " + props.apiKey())
                .build();
        this.model = props.embeddingModel();
    }

    record EmbeddingRequest(String model, List<String> input) {}
    record EmbeddingData(int index, float[] embedding) {}
    record EmbeddingResponse(List<EmbeddingData> data) {}

    @Override
    public List<float[]> embed(List<String> texts) {
        EmbeddingResponse response = rest.post()
                .uri("/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmbeddingRequest(model, texts))
                .retrieve()
                .body(EmbeddingResponse.class);
        return response.data().stream()
                .sorted(Comparator.comparingInt(EmbeddingData::index))
                .map(EmbeddingData::embedding)
                .toList();
    }
}
