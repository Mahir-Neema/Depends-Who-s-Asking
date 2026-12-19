package com.securerag.events;

import com.securerag.ingest.IngestionHandler;

/** No-Kafka mode: ingest synchronously inside the upload request (MVP behavior). */
public class InlineEventPublisher implements EventPublisher {

    private final IngestionHandler handler;

    public InlineEventPublisher(IngestionHandler handler) {
        this.handler = handler;
    }

    @Override
    public void publishDocumentUploaded(DocumentUploadedEvent event) {
        handler.handle(event);
    }
}
