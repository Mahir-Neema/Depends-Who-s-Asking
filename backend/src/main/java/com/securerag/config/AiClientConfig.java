package com.securerag.config;

import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.EchoLlmClient;
import com.securerag.ai.FakeEmbeddingClient;
import com.securerag.ai.GeminiEmbeddingClient;
import com.securerag.ai.GeminiLlmClient;
import com.securerag.ai.LlmClient;
import com.securerag.ai.OpenAiEmbeddingClient;
import com.securerag.ai.OpenAiLlmClient;
import com.securerag.cache.CacheProperties;
import com.securerag.cache.CachingEmbeddingClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.client.RestClient;

@Configuration
public class AiClientConfig {

    private static final Logger log = LoggerFactory.getLogger(AiClientConfig.class);

    @Bean
    public EmbeddingClient embeddingClient(GeminiProperties gemini, OpenAiProperties openai,
                                           @Value("${securerag.redis.enabled:false}") boolean redisEnabled,
                                           ObjectProvider<StringRedisTemplate> redis,
                                           CacheProperties cache) {
        EmbeddingClient base;
        if (gemini.apiKey() != null && !gemini.apiKey().isBlank()) {
            log.info("Using GeminiEmbeddingClient (model={})", gemini.embeddingModel());
            base = new GeminiEmbeddingClient(gemini, RestClient.builder());
        } else if (openai.apiKey() != null && !openai.apiKey().isBlank()) {
            log.info("Using OpenAiEmbeddingClient (model={})", openai.embeddingModel());
            base = new OpenAiEmbeddingClient(openai, RestClient.builder());
        } else {
            log.warn("No API key set — using FakeEmbeddingClient (deterministic, non-semantic)");
            base = new FakeEmbeddingClient();
        }
        StringRedisTemplate template = redis.getIfAvailable();
        if (redisEnabled && template != null) {
            String model = (gemini.apiKey() != null && !gemini.apiKey().isBlank())
                    ? gemini.embeddingModel() : openai.embeddingModel();
            return new CachingEmbeddingClient(base, template, model,
                    Duration.ofSeconds(cache.embeddingTtlSeconds()));
        }
        return base;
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
