package com.securerag.user;

import com.securerag.authz.PermissionRepository;
import com.securerag.document.DocumentRepository;
import com.securerag.authz.AuthorizationService;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserAccessController {

    public record UserAccessSummary(String userId, List<DocumentAccess> documents) {}
    public record DocumentAccess(String documentId, String documentName, String permission, boolean isOwner) {}

    private final UserRepository users;
    private final DocumentRepository documents;
    private final PermissionRepository permissions;
    private final AuthorizationService authz;

    public UserAccessController(UserRepository users, DocumentRepository documents,
                                 PermissionRepository permissions, AuthorizationService authz) {
        this.users = users;
        this.documents = documents;
        this.permissions = permissions;
        this.authz = authz;
    }

    @GetMapping("/api/user-access")
    public List<UserAccessSummary> allUserAccess() {
        var allDocs = documents.findAll();
        var allUsers = users.findAll();

        return allUsers.stream().map(user -> {
            Set<String> accessible = authz.listAccessibleDocumentIds(user.id());
            List<DocumentAccess> docs = allDocs.stream()
                    .filter(d -> accessible.contains(d.id()))
                    .map(d -> {
                        String perm = permissions.findByDocument(d.id()).stream()
                                .filter(p -> p.userId().equals(user.id()))
                                .map(p -> p.permission().name())
                                .findFirst()
                                .orElse(d.ownerId().equals(user.id()) ? "OWNER" : "NONE");
                        return new DocumentAccess(d.id(), d.name(), perm,
                                d.ownerId().equals(user.id()));
                    })
                    .toList();
            return new UserAccessSummary(user.id(), docs);
        }).toList();
    }
}
