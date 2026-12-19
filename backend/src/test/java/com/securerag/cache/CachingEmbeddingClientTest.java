package com.securerag.cache;

import com.securerag.ai.EmbeddingClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CachingEmbeddingClientTest {

    static class RecordingEmbeddingClient implements EmbeddingClient {
        final List<List<String>> batches = new ArrayList<>();

        @Override
        public List<float[]> embed(List<String> texts) {
            batches.add(texts);
            return texts.stream().map(t -> new float[]{t.length(), 0.5f}).toList();
        }
    }

    StringRedisTemplate redis = RedisTestSupport.template();
    RecordingEmbeddingClient inner = new RecordingEmbeddingClient();
    CachingEmbeddingClient cache =
            new CachingEmbeddingClient(inner, redis, "text-embedding-3-small", Duration.ofHours(1));

    @BeforeEach
    void flush() {
        RedisTestSupport.flush(redis);
    }

    @Test
    void secondEmbeddingOfSameTextDoesNotCallInner() {
        float[] first = cache.embedOne("hello");
        float[] second = cache.embedOne("hello");
        assertArrayEquals(first, second, 0f);
        assertEquals(1, inner.batches.size());
    }

    @Test
    void mixedBatchOnlyEmbedsMissesAndPreservesOrder() {
        cache.embedOne("b");
        List<float[]> out = cache.embed(List.of("a", "b", "ccc"));
        assertEquals(2, inner.batches.size());
        assertEquals(List.of("a", "ccc"), inner.batches.get(1));
        assertEquals(1f, out.get(0)[0]);
        assertEquals(1f, out.get(1)[0]);
        assertEquals(3f, out.get(2)[0]);
    }

    @Test
    void failsOpenWhenRedisIsDown() {
        CachingEmbeddingClient dead = new CachingEmbeddingClient(
                inner, RedisTestSupport.template("localhost", 1), "m", Duration.ofHours(1));
        assertEquals(5f, dead.embedOne("hello")[0]);
    }
}
