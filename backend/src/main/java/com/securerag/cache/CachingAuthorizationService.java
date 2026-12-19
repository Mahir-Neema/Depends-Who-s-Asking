package com.securerag.cache;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Permission cache (PRD §22). Redis is never the source of truth: entries carry a
 * TTL, are deleted on permission change, and any Redis failure falls through to
 * the wrapped service.
 */
public class CachingAuthorizationService implements AuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(CachingAuthorizationService.class);

    private final AuthorizationService inner;
    private final StringRedisTemplate redis;
    private final VersionedKeys keys;
    private final Duration ttl;

    public CachingAuthorizationService(AuthorizationService inner, StringRedisTemplate redis, Duration ttl) {
        this.inner = inner;
        this.redis = redis;
        this.keys = new VersionedKeys(redis);
        this.ttl = ttl;
    }

    @Override
    public boolean checkPermission(String userId, String documentId, PermissionType required) {
        String[] parts = {"authz", "check", userId, documentId, required.name()};
        Optional<String> cached = tryGet(parts);
        if (cached.isPresent()) {
            return "1".equals(cached.get());
        }
        boolean allowed = inner.checkPermission(userId, documentId, required);
        trySet(allowed ? "1" : "0", parts);
        return allowed;
    }

    @Override
    public Set<String> listAccessibleDocumentIds(String userId) {
        String[] parts = {"authz", "docs", userId};
        Optional<String> cached = tryGet(parts);
        if (cached.isPresent()) {
            String value = cached.get();
            return value.isEmpty() ? new HashSet<>() : new HashSet<>(Arrays.asList(value.split(",")));
        }
        Set<String> ids = inner.listAccessibleDocumentIds(userId);
        trySet(String.join(",", ids), parts);
        return ids;
    }

    @Override
    public void invalidate(String userId, String documentId) {
        try {
            List<String> stale = new ArrayList<>();
            stale.add(keys.key("authz", "docs", userId));
            for (PermissionType p : PermissionType.values()) {
                stale.add(keys.key("authz", "check", userId, documentId, p.name()));
            }
            redis.delete(stale);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during invalidate ({}); entries expire by TTL", e.getMessage());
        }
        inner.invalidate(userId, documentId);
    }

    @Override
    public void invalidateAll() {
        try {
            keys.bump();
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during invalidateAll ({})", e.getMessage());
        }
        inner.invalidateAll();
    }

    private Optional<String> tryGet(String... parts) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(keys.key(parts)));
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, bypassing permission cache ({})", e.getMessage());
            return Optional.empty();
        }
    }

    private void trySet(String value, String... parts) {
        try {
            redis.opsForValue().set(keys.key(parts), value, ttl);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, not caching ({})", e.getMessage());
        }
    }
}
