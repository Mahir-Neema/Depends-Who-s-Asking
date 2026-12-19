package com.securerag.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "securerag.cache")
public record CacheProperties(@DefaultValue("300") int authzTtlSeconds,
                              @DefaultValue("60") int queryTtlSeconds,
                              @DefaultValue("86400") int embeddingTtlSeconds) {
}
