package com.securerag.ingest;

import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.events.DocumentUploadedEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Shared by the inline publisher and the Kafka listener. Idempotent: delivery is
 * at-least-once, so a redelivered event for a READY document is a no-op.
 */
@Service
public class IngestionHandler {

    private static final Logger log = LoggerFactory.getLogger(IngestionHandler.class);

    private final DocumentRepository documents;
    private final IngestionService ingestion;

    public IngestionHandler(DocumentRepository documents, IngestionService ingestion) {
        this.documents = documents;
        this.ingestion = ingestion;
    }

    public void handle(DocumentUploadedEvent event) {
        Document doc = documents.findById(event.documentId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown document: " + event.documentId()));
        if ("READY".equals(doc.status())) {
            log.info("document={} already READY, skipping duplicate event", doc.id());
            return;
        }
        if (doc.storagePath() == null) {
            throw new IllegalArgumentException("Document " + doc.id() + " has no storage path");
        }
        byte[] data;
        try {
            data = Files.readAllBytes(Path.of(doc.storagePath()));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read stored file for " + doc.id(), e);
        }
        ingestion.ingest(doc.id(), doc.name(), data);
    }
}
