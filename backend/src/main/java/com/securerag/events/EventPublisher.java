package com.securerag.events;

public interface EventPublisher {

    void publishDocumentUploaded(DocumentUploadedEvent event);
}
