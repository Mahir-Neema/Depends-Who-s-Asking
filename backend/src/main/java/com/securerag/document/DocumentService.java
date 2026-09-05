package com.securerag.document;

import com.securerag.ingest.IngestionService;
import com.securerag.user.User;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {

    private final DocumentRepository documents;
    private final IngestionService ingestion;
    private final Path uploadDir;

    public DocumentService(DocumentRepository documents, IngestionService ingestion,
                           @Value("${securerag.upload-dir:./data/uploads}") String uploadDir) {
        this.documents = documents;
        this.ingestion = ingestion;
        this.uploadDir = Path.of(uploadDir);
    }

    public Document upload(User owner, String filename, byte[] bytes) {
        String id = "doc_" + UUID.randomUUID();
        try {
            Files.createDirectories(uploadDir);
            Path stored = uploadDir.resolve(id);
            Files.write(stored, bytes);
            documents.save(new Document(id, filename, owner.id(), owner.tenantId(),
                    stored.toString(), "PENDING"));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store upload " + filename, e);
        }
        ingestion.ingest(id, filename, bytes); // synchronous in MVP; Kafka takes over in Phase 4
        return documents.findById(id).orElseThrow();
    }

    public void delete(Document doc) {
        try {
            if (doc.storagePath() != null) {
                Files.deleteIfExists(Path.of(doc.storagePath()));
            }
        } catch (IOException ignored) {
        }
        documents.deleteById(doc.id());
    }
}
