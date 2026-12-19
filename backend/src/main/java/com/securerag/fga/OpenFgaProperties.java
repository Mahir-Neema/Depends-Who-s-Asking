package com.securerag.fga;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "securerag.openfga")
public record OpenFgaProperties(String url, String storeName) {
}
