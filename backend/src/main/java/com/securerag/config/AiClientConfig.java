package com.securerag.config;

import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.EchoLlmClient;
import com.securerag.ai.FakeEmbeddingClient;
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
    public EmbeddingClient embeddingClient(OpenAiProperties props) {
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.warn("OPENAI_API_KEY not set — using FakeEmbeddingClient (deterministic, non-semantic)");
            return new FakeEmbeddingClient();
        }
        return new OpenAiEmbeddingClient(props, RestClient.builder());
    }

    @Bean
    public LlmClient llmClient(OpenAiProperties props) {
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.warn("OPENAI_API_KEY not set — using EchoLlmClient (echoes authorized context)");
            return new EchoLlmClient();
        }
        return new OpenAiLlmClient(props, RestClient.builder());
    }
}
