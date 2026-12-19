package com.securerag.document;

import com.securerag.auth.CurrentUserService;
import com.securerag.authz.AuthorizationService;
import com.securerag.user.User;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import com.securerag.authz.PermissionType;
import com.securerag.events.EventPublishException;
import com.securerag.ingest.IngestionException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DocumentController {

    public record DocumentResponse(String id, String name, String ownerId, String status) {
        static DocumentResponse from(Document d) {
            return new DocumentResponse(d.id(), d.name(), d.ownerId(), d.status());
        }
    }

    private final DocumentService documentService;
    private final DocumentRepository documents;
    private final AuthorizationService authz;
    private final CurrentUserService currentUser;

    public DocumentController(DocumentService documentService, DocumentRepository documents,
                              AuthorizationService authz, CurrentUserService currentUser) {
        this.documentService = documentService;
        this.documents = documents;
        this.authz = authz;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/documents")
    public DocumentResponse upload(@RequestHeader(value = "X-User-Id", required = false) String userId,
                                   @RequestParam("file") MultipartFile file) throws IOException {
        User user = currentUser.require(userId);
        return DocumentResponse.from(
                documentService.upload(user, file.getOriginalFilename(), file.getBytes()));
    }

    @GetMapping("/api/documents")
    public List<DocumentResponse> list(@RequestHeader(value = "X-User-Id", required = false) String userId) {
        User user = currentUser.require(userId);
        List<Document> all = documents.findAll();
        if (!"ADMIN".equals(user.role())) {
            Set<String> allowed = authz.listAccessibleDocumentIds(user.id());
            all = all.stream().filter(d -> allowed.contains(d.id())).toList();
        }
        return all.stream().map(DocumentResponse::from).toList();
    }

    private static final Set<String> SEED_DOCS = Set.of("q3-financials.txt", "engineering-roadmap.txt");

    @DeleteMapping("/api/documents/{id}")
    public void delete(@RequestHeader(value = "X-User-Id", required = false) String userId,
                       @PathVariable String id) {
        User user = currentUser.require(userId);
        Document doc = documents.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        if (SEED_DOCS.contains(doc.name())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot delete sample documents");
        }
        if (!"ADMIN".equals(user.role()) && !doc.ownerId().equals(user.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admin or owner can delete");
        }
        documentService.delete(doc);
    }

    @GetMapping("/api/documents/{documentId}")
    public DocumentResponse get(@RequestHeader(value = "X-User-Id", required = false) String userId,
                                @PathVariable String documentId) {
        User user = currentUser.require(userId);
        Document doc = documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown document"));
        boolean allowed = "ADMIN".equals(user.role())
                || authz.checkPermission(user.id(), documentId, PermissionType.VIEWER);
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown document");
        }
        return DocumentResponse.from(doc);
    }

    @ExceptionHandler(IngestionException.class)
    public ResponseEntity<String> ingestionFailed(IngestionException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(e.getMessage());
    }

    @ExceptionHandler(EventPublishException.class)
    public ResponseEntity<String> publishFailed(EventPublishException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(e.getMessage());
    }
}
