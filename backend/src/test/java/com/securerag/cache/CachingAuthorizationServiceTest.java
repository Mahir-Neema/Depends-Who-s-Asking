package com.securerag.cache;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CachingAuthorizationServiceTest {

    static class CountingAuthorizationService implements AuthorizationService {
        final Set<String> readable = new HashSet<>();
        int checks;
        int lists;

        @Override
        public boolean checkPermission(String userId, String documentId, PermissionType required) {
            checks++;
            return readable.contains(documentId);
        }

        @Override
        public Set<String> listAccessibleDocumentIds(String userId) {
            lists++;
            return new HashSet<>(readable);
        }
    }

    StringRedisTemplate redis = RedisTestSupport.template();
    CountingAuthorizationService inner = new CountingAuthorizationService();
    CachingAuthorizationService cache =
            new CachingAuthorizationService(inner, redis, Duration.ofSeconds(60));

    @BeforeEach
    void flush() {
        RedisTestSupport.flush(redis);
        inner.readable.add("doc_1");
    }

    @Test
    void cachesPermissionChecksWithTtl() {
        assertTrue(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertTrue(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertEquals(1, inner.checks);

        String key = new VersionedKeys(redis).key("authz", "check", "alice", "doc_1", "VIEWER");
        Long ttl = redis.getExpire(key);
        assertTrue(ttl != null && ttl > 0 && ttl <= 60, "expected a TTL, got " + ttl);
    }

    @Test
    void cachesAccessibleDocumentsIncludingEmptySets() {
        assertEquals(Set.of("doc_1"), cache.listAccessibleDocumentIds("alice"));
        assertEquals(Set.of("doc_1"), cache.listAccessibleDocumentIds("alice"));
        assertEquals(1, inner.lists);

        inner.readable.clear();
        assertEquals(Set.of(), cache.listAccessibleDocumentIds("bob"));
        assertEquals(Set.of(), cache.listAccessibleDocumentIds("bob"));
        assertEquals(2, inner.lists);
    }

    @Test
    void invalidateDropsBothCachesForThatUserAndDocument() {
        cache.checkPermission("alice", "doc_1", PermissionType.VIEWER);
        cache.listAccessibleDocumentIds("alice");
        inner.readable.clear();

        assertTrue(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER),
                "before invalidation the cached answer is returned (TTL bounds staleness)");
        cache.invalidate("alice", "doc_1");

        assertFalse(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertEquals(Set.of(), cache.listAccessibleDocumentIds("alice"));
    }

    @Test
    void invalidateAllBumpsTheVersionSoEveryKeyMisses() {
        cache.checkPermission("alice", "doc_1", PermissionType.VIEWER);
        cache.checkPermission("bob", "doc_1", PermissionType.VIEWER);
        assertEquals(2, inner.checks);

        cache.invalidateAll();

        cache.checkPermission("alice", "doc_1", PermissionType.VIEWER);
        cache.checkPermission("bob", "doc_1", PermissionType.VIEWER);
        assertEquals(4, inner.checks);
    }

    @Test
    void failsOpenToTheDatabaseWhenRedisIsDown() {
        StringRedisTemplate down = RedisTestSupport.template("localhost", 1);
        CachingAuthorizationService cacheWithDeadRedis =
                new CachingAuthorizationService(inner, down, Duration.ofSeconds(60));

        assertTrue(cacheWithDeadRedis.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertEquals(Set.of("doc_1"), cacheWithDeadRedis.listAccessibleDocumentIds("alice"));
        assertEquals(1, inner.checks);
        assertEquals(1, inner.lists);
    }
}
