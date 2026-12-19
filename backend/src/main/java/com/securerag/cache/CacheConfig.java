package com.securerag.cache;

import tools.jackson.databind.ObjectMapper;
import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.chunk.ChunkRepository;
import com.securerag.query.PromptBuilder;
import com.securerag.query.QueryService;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
@ConditionalOnProperty(name = "securerag.redis.enabled", havingValue = "true")
public class CacheConfig {

    @Bean
    @Primary
    public AuthorizationService cachingAuthorizationService(
            @Qualifier("baseAuthorizationService") AuthorizationService inner,
            StringRedisTemplate redis, CacheProperties props) {
        return new CachingAuthorizationService(inner, redis, Duration.ofSeconds(props.authzTtlSeconds()));
    }

    @Bean
    @Primary
    public QueryService cachingQueryService(EmbeddingClient embeddings, AuthorizationService authz,
                                            ChunkRepository chunks, LlmClient llm, PromptBuilder prompts,
                                            @Value("${securerag.top-k:10}") int topK,
                                            StringRedisTemplate redis, ObjectMapper mapper,
                                            CacheProperties props) {
        return new CachingQueryService(embeddings, authz, chunks, llm, prompts, topK,
                redis, mapper, Duration.ofSeconds(props.queryTtlSeconds()));
    }
}
