package com.securerag.document;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionStore;
import com.securerag.events.DocumentUploadedEvent;
import com.securerag.events.EventPublisher;
import com.securerag.query.QueryService;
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
    private final EventPublisher publisher;
    private final AuthorizationService authz;
    private final QueryService queryService;
    private final PermissionStore permissionStore;
    private final Path uploadDir;

    public DocumentService(DocumentRepository documents, EventPublisher publisher,
                           AuthorizationService authz, QueryService queryService,
                           PermissionStore permissionStore,
                           @Value("${securerag.upload-dir:./data/uploads}") String uploadDir) {
        this.documents = documents;
        this.publisher = publisher;
        this.authz = authz;
        this.queryService = queryService;
        this.permissionStore = permissionStore;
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
            permissionStore.registerOwner(id, owner.id());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store upload " + filename, e);
        }
        authz.invalidate(owner.id(), id);       // owner's accessible-document set changed
        queryService.invalidateUser(owner.id());
        // Inline publisher ingests right here; Kafka publisher hands off to the worker.
        publisher.publishDocumentUploaded(DocumentUploadedEvent.of(id, owner.tenantId()));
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
