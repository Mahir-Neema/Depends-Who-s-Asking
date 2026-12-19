package com.securerag.ingest;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.events.DocumentUploadedEvent;
import com.securerag.events.InlineEventPublisher;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IngestionHandlerTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired IngestionHandler handler;

    @TempDir Path tempDir;

    @BeforeEach
    void seed() throws IOException {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        Path stored = tempDir.resolve("doc_1");
        Files.writeString(stored, "Q3 revenue was $42M.");
        documents.save(new Document("doc_1", "q3.txt", "admin", "tenant_1", stored.toString(), "PENDING"));
    }

    @Test
    void readsStoredFileAndIngests() {
        handler.handle(DocumentUploadedEvent.of("doc_1", "tenant_1"));
        assertEquals("READY", documents.findById("doc_1").orElseThrow().status());
        Integer chunks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = 'doc_1'", Integer.class);
        assertEquals(1, chunks);
    }

    @Test
    void skipsDocumentsAlreadyReady() {
        documents.updateStatus("doc_1", "READY");
        handler.handle(DocumentUploadedEvent.of("doc_1", "tenant_1"));
        Integer chunks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = 'doc_1'", Integer.class);
        assertEquals(0, chunks, "a READY document must not be re-ingested on redelivery");
    }

    @Test
    void rejectsUnknownDocuments() {
        assertThrows(IllegalArgumentException.class,
                () -> handler.handle(DocumentUploadedEvent.of("doc_missing", "tenant_1")));
    }

    @Test
    void inlinePublisherIngestsImmediately() {
        new InlineEventPublisher(handler).publishDocumentUploaded(
                DocumentUploadedEvent.of("doc_1", "tenant_1"));
        assertEquals("READY", documents.findById("doc_1").orElseThrow().status());
    }
}
