package com.securerag.ingest;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IngestionServiceTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired IngestionService ingestion;

    @BeforeEach
    void seed() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        documents.save(new Document("doc_1", "report.txt", "admin", "tenant_1", null, "PENDING"));
    }

    @Test
    void ingestPersistsEmbeddedChunksAndMarksDocumentReady() {
        byte[] bytes = "Q3 revenue was $42M. Margins improved to 71 percent."
                .getBytes(StandardCharsets.UTF_8);

        ingestion.ingest("doc_1", "report.txt", bytes);

        Integer chunkCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = 'doc_1' AND embedding IS NOT NULL",
                Integer.class);
        assertTrue(chunkCount != null && chunkCount >= 1);
        assertEquals("READY", documents.findById("doc_1").orElseThrow().status());
    }

    @Test
    void failedIngestionMarksDocumentFailedAndRethrows() {
        assertThrows(IngestionException.class,
                () -> ingestion.ingest("doc_1", "report.xlsx", new byte[]{1, 2, 3}));
        assertEquals("FAILED", documents.findById("doc_1").orElseThrow().status());
    }
}
