package com.securerag.query;

public record QueryDebug(String requestId, int candidateChunks, int authorizedChunks,
                         long retrievalMillis, long llmMillis, boolean cached) {
}
