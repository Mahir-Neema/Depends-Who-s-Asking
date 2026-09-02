package com.securerag.ingest;

public class IngestionException extends RuntimeException {
    public IngestionException(String documentId, Throwable cause) {
        super("Ingestion failed for document " + documentId, cause);
    }
}
