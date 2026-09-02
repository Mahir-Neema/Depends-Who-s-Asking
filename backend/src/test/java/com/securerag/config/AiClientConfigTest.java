package com.securerag.config;

import com.securerag.ai.FakeEmbeddingClient;
import com.securerag.ai.OpenAiEmbeddingClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class AiClientConfigTest {

    private final AiClientConfig config = new AiClientConfig();

    @Test
    void blankApiKeyFallsBackToFakeEmbeddings() {
        OpenAiProperties props = new OpenAiProperties("", "text-embedding-3-small", "gpt-4o-mini",
                "https://api.openai.com/v1");
        assertInstanceOf(FakeEmbeddingClient.class, config.embeddingClient(props));
    }

    @Test
    void presentApiKeyUsesOpenAiEmbeddings() {
        OpenAiProperties props = new OpenAiProperties("sk-test", "text-embedding-3-small", "gpt-4o-mini",
                "https://api.openai.com/v1");
        assertInstanceOf(OpenAiEmbeddingClient.class, config.embeddingClient(props));
    }
}
