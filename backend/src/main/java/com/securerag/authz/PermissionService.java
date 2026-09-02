package com.securerag.authz;

import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PermissionService {

    private final PermissionRepository permissions;
    private final DocumentRepository documents;
    private final UserRepository users;
    private final AuthorizationService authz;

    public PermissionService(PermissionRepository permissions, DocumentRepository documents,
                             UserRepository users, AuthorizationService authz) {
        this.permissions = permissions;
        this.documents = documents;
        this.users = users;
        this.authz = authz;
    }

    public void grant(User actor, String documentId, String targetUserId, PermissionType permission) {
        requireCanManage(actor, documentId);
        users.findById(targetUserId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown user: " + targetUserId));
        permissions.upsert(targetUserId, documentId, permission);
    }

    public void revoke(User actor, String documentId, String targetUserId) {
        requireCanManage(actor, documentId);
        permissions.delete(targetUserId, documentId);
    }

    public List<PermissionGrant> list(User actor, String documentId) {
        requireCanManage(actor, documentId);
        return permissions.findByDocument(documentId);
    }

    private void requireCanManage(User actor, String documentId) {
        Document doc = documents.findById(documentId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown document: " + documentId));
        boolean isAdmin = "ADMIN".equals(actor.role());
        boolean isOwner = doc.ownerId().equals(actor.id())
                || authz.checkPermission(actor.id(), documentId, PermissionType.OWNER);
        if (!isAdmin && !isOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only admins or document owners can manage permissions");
        }
    }
}
