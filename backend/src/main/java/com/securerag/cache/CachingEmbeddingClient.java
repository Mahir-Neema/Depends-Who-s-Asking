package com.securerag.cache;

import com.securerag.ai.EmbeddingClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Content-addressed embedding cache; safe to share across users. */
public class CachingEmbeddingClient implements EmbeddingClient {

    private static final Logger log = LoggerFactory.getLogger(CachingEmbeddingClient.class);

    private final EmbeddingClient inner;
    private final StringRedisTemplate redis;
    private final String model;
    private final Duration ttl;

    public CachingEmbeddingClient(EmbeddingClient inner, StringRedisTemplate redis, String model, Duration ttl) {
        this.inner = inner;
        this.redis = redis;
        this.model = model;
        this.ttl = ttl;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<String> keys = texts.stream().map(t -> "securerag:emb:" + model + ":" + sha256(t)).toList();
        List<String> cached = tryMultiGet(keys);

        float[][] out = new float[texts.size()][];
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) {
            String hit = cached.get(i);
            if (hit != null) {
                out[i] = decode(hit);
            } else {
                missing.add(i);
            }
        }
        if (!missing.isEmpty()) {
            List<float[]> fresh = inner.embed(missing.stream().map(texts::get).toList());
            for (int j = 0; j < missing.size(); j++) {
                int i = missing.get(j);
                out[i] = fresh.get(j);
                trySet(keys.get(i), encode(fresh.get(j)));
            }
        }
        return Arrays.asList(out);
    }

    private List<String> tryMultiGet(List<String> keys) {
        try {
            List<String> values = redis.opsForValue().multiGet(keys);
            return values != null ? values : Collections.nCopies(keys.size(), null);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, bypassing embedding cache ({})", e.getMessage());
            return Collections.nCopies(keys.size(), null);
        }
    }

    private void trySet(String key, String value) {
        try {
            redis.opsForValue().set(key, value, ttl);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, not caching embedding ({})", e.getMessage());
        }
    }

    static String encode(float[] v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.toString();
    }

    static float[] decode(String s) {
        String[] parts = s.split(",");
        float[] v = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            v[i] = Float.parseFloat(parts[i]);
        }
        return v;
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
