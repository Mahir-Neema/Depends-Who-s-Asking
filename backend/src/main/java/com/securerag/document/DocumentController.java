package com.securerag.document;

import com.securerag.auth.CurrentUserService;
import com.securerag.authz.AuthorizationService;
import com.securerag.user.User;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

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
        User admin = currentUser.requireAdmin(userId);
        return DocumentResponse.from(
                documentService.upload(admin, file.getOriginalFilename(), file.getBytes()));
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
}
