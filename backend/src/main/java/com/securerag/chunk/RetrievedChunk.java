package com.securerag.chunk;

public record RetrievedChunk(String chunkId, String documentId, String documentName,
                             String content, double distance) {
}
