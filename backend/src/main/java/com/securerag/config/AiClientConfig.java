package com.securerag.config;

import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.EchoLlmClient;
import com.securerag.ai.FakeEmbeddingClient;
import com.securerag.ai.GeminiEmbeddingClient;
import com.securerag.ai.GeminiLlmClient;
import com.securerag.ai.LlmClient;
import com.securerag.ai.OpenAiEmbeddingClient;
import com.securerag.ai.OpenAiLlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class AiClientConfig {

    private static final Logger log = LoggerFactory.getLogger(AiClientConfig.class);

    @Bean
    public EmbeddingClient embeddingClient(GeminiProperties gemini, OpenAiProperties openai) {
        if (gemini.apiKey() != null && !gemini.apiKey().isBlank()) {
            log.info("Using GeminiEmbeddingClient (model={})", gemini.embeddingModel());
            return new GeminiEmbeddingClient(gemini, RestClient.builder());
        }
        if (openai.apiKey() != null && !openai.apiKey().isBlank()) {
            log.info("Using OpenAiEmbeddingClient (model={})", openai.embeddingModel());
            return new OpenAiEmbeddingClient(openai, RestClient.builder());
        }
        log.warn("No API key set — using FakeEmbeddingClient (deterministic, non-semantic)");
        return new FakeEmbeddingClient();
    }

    @Bean
    public LlmClient llmClient(GeminiProperties gemini, OpenAiProperties openai) {
        if (gemini.apiKey() != null && !gemini.apiKey().isBlank()) {
            log.info("Using GeminiLlmClient (model={})", gemini.chatModel());
            return new GeminiLlmClient(gemini, RestClient.builder());
        }
        if (openai.apiKey() != null && !openai.apiKey().isBlank()) {
            log.info("Using OpenAiLlmClient (model={})", openai.chatModel());
            return new OpenAiLlmClient(openai, RestClient.builder());
        }
        log.warn("No API key set — using EchoLlmClient (echoes authorized context)");
        return new EchoLlmClient();
    }
}
