package com.securerag.events;

/** PRD §21 event. Only ids travel; the worker reads bytes from storage_path. */
public record DocumentUploadedEvent(String event, String documentId, String tenantId) {

    public static final String TYPE = "DOCUMENT_UPLOADED";

    public static DocumentUploadedEvent of(String documentId, String tenantId) {
        return new DocumentUploadedEvent(TYPE, documentId, tenantId);
    }
}
