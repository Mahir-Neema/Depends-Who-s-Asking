package com.securerag.cache;

import tools.jackson.databind.ObjectMapper;
import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.chunk.ChunkRepository;
import com.securerag.chunk.RetrievedChunk;
import com.securerag.query.PromptBuilder;
import com.securerag.query.QueryResult;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CachingQueryServiceTest {

    @Mock EmbeddingClient embeddings;
    @Mock AuthorizationService authz;
    @Mock ChunkRepository chunks;
    @Mock LlmClient llm;

    StringRedisTemplate redis = RedisTestSupport.template();
    CachingQueryService service;

    @BeforeEach
    void setUp() {
        RedisTestSupport.flush(redis);
        service = new CachingQueryService(embeddings, authz, chunks, llm, new PromptBuilder(), 10,
                redis, new ObjectMapper(), Duration.ofSeconds(60));
        when(embeddings.embedOne(anyString())).thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds(anyString())).thenReturn(Set.of("doc_1"));
        when(chunks.searchAuthorized(any(), any(), anyInt())).thenReturn(List.of(
                new RetrievedChunk("c1", "doc_1", "Doc 1", "content", 0.1)));
        when(authz.checkPermission(anyString(), eq("doc_1"), eq(PermissionType.VIEWER))).thenReturn(true);
        when(llm.complete(anyString(), anyString())).thenReturn("answer");
    }

    @Test
    void repeatedQuestionForSameUserIsServedFromCache() {
        QueryResult first = service.answer("alice", "What was Q3 revenue?");
        QueryResult second = service.answer("alice", "  what was q3 REVENUE?  ");

        assertFalse(first.debug().cached());
        assertTrue(second.debug().cached());
        assertEquals(first.answer(), second.answer());
        assertEquals(first.sources(), second.sources());
        verify(llm, times(1)).complete(anyString(), anyString());
    }

    @Test
    void cacheIsPerUser() {
        service.answer("alice", "What was Q3 revenue?");
        QueryResult bob = service.answer("bob", "What was Q3 revenue?");
        assertFalse(bob.debug().cached());
        verify(llm, times(2)).complete(anyString(), anyString());
    }

    @Test
    void invalidateUserDropsOnlyThatUsersEntries() {
        service.answer("alice", "q");
        service.answer("bob", "q");
        service.invalidateUser("alice");
        assertFalse(service.answer("alice", "q").debug().cached());
        assertTrue(service.answer("bob", "q").debug().cached());
    }

    @Test
    void invalidateAllDropsEverything() {
        service.answer("alice", "q");
        service.invalidateAll();
        assertFalse(service.answer("alice", "q").debug().cached());
    }
}
