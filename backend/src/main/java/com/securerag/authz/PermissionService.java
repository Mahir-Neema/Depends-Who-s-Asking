package com.securerag.authz;

import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.query.QueryService;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PermissionService {

    private final PermissionStore store;
    private final DocumentRepository documents;
    private final UserRepository users;
    private final AuthorizationService authz;
    private final QueryService queryService;

    public PermissionService(PermissionStore store, DocumentRepository documents, UserRepository users,
                             AuthorizationService authz, QueryService queryService) {
        this.store = store;
        this.documents = documents;
        this.users = users;
        this.authz = authz;
        this.queryService = queryService;
    }

    public void grant(User actor, String documentId, String subject, PermissionType permission) {
        requireCanManage(actor, documentId);
        Subjects.requireSubject(subject);
        if (Subjects.isUser(subject)) {
            users.findById(Subjects.userId(subject)).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown user: " + Subjects.userId(subject)));
        }
        store.grant(subject, documentId, permission);
        invalidateAfterChange(subject, documentId);
    }

    public void revoke(User actor, String documentId, String subject) {
        requireCanManage(actor, documentId);
        Subjects.requireSubject(subject);
        store.revoke(subject, documentId);
        invalidateAfterChange(subject, documentId);
    }

    public List<Grant> list(User actor, String documentId) {
        requireCanManage(actor, documentId);
        return store.listGrants(documentId);
    }

    public void addMember(User admin, String container, String subject) {
        requireAdmin(admin);
        Subjects.requireContainer(container);
        Subjects.requireSubject(subject);
        if (container.startsWith("group:") && !Subjects.isUser(subject)) {
            throw new InvalidSubjectException(subject + " (groups accept only user:<id> members)");
        }
        store.addMember(container, subject);
        invalidateEverything();
    }

    public void removeMember(User admin, String container, String subject) {
        requireAdmin(admin);
        Subjects.requireContainer(container);
        Subjects.requireSubject(subject);
        store.removeMember(container, subject);
        invalidateEverything();
    }

    public List<String> listMembers(User admin, String container) {
        requireAdmin(admin);
        Subjects.requireContainer(container);
        return store.listMembers(container);
    }

    private void requireAdmin(User actor) {
        if (!"ADMIN".equals(actor.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required");
        }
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

    /** User-level changes invalidate one user; group/project changes have unknown blast radius. */
    private void invalidateAfterChange(String subject, String documentId) {
        if (Subjects.isUser(subject)) {
            String userId = Subjects.userId(subject);
            authz.invalidate(userId, documentId);
            queryService.invalidateUser(userId);
        } else {
            invalidateEverything();
        }
    }

    private void invalidateEverything() {
        authz.invalidateAll();
        queryService.invalidateAll();
    }
}
