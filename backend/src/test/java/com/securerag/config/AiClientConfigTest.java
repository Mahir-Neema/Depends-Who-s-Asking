package com.securerag.config;

import com.securerag.ai.FakeEmbeddingClient;
import com.securerag.ai.GeminiEmbeddingClient;
import com.securerag.ai.OpenAiEmbeddingClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class AiClientConfigTest {

    private final AiClientConfig config = new AiClientConfig();

    private static final GeminiProperties NO_GEMINI =
            new GeminiProperties("", "gemini-embedding-001", "gemini-2.5-flash",
                    "https://generativelanguage.googleapis.com");
    private static final OpenAiProperties NO_OPENAI =
            new OpenAiProperties("", "text-embedding-3-small", "gpt-4o-mini",
                    "https://api.openai.com/v1");

    @Test
    void noKeysFallsBackToFakeEmbeddings() {
        assertInstanceOf(FakeEmbeddingClient.class, config.embeddingClient(NO_GEMINI, NO_OPENAI));
    }

    @Test
    void openaiKeyUsesOpenAiEmbeddings() {
        OpenAiProperties openai = new OpenAiProperties("sk-test", "text-embedding-3-small", "gpt-4o-mini",
                "https://api.openai.com/v1");
        assertInstanceOf(OpenAiEmbeddingClient.class, config.embeddingClient(NO_GEMINI, openai));
    }

    @Test
    void geminiKeyUsesGeminiEmbeddings() {
        GeminiProperties gemini = new GeminiProperties("test-key", "gemini-embedding-001", "gemini-2.5-flash",
                "https://generativelanguage.googleapis.com");
        assertInstanceOf(GeminiEmbeddingClient.class, config.embeddingClient(gemini, NO_OPENAI));
    }
}
