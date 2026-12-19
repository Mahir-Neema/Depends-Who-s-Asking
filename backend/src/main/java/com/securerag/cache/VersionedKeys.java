package com.securerag.cache;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Every authorization/query cache key embeds a global version number, so
 * bumping it invalidates everything at once (old keys just expire).
 */
public class VersionedKeys {

    static final String NAMESPACE = "securerag";
    private static final String VERSION_KEY = NAMESPACE + ":version";

    private final StringRedisTemplate redis;

    public VersionedKeys(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String version() {
        String v = redis.opsForValue().get(VERSION_KEY);
        return v == null ? "0" : v;
    }

    public String key(String... parts) {
        return NAMESPACE + ":v" + version() + ":" + String.join(":", parts);
    }

    public void bump() {
        redis.opsForValue().increment(VERSION_KEY);
    }
}
