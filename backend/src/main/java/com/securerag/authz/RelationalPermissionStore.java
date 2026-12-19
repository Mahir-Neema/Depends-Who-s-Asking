package com.securerag.authz;

import java.util.List;

/** MVP backend: user subjects only; ownership lives in documents.owner_id. */
public class RelationalPermissionStore implements PermissionStore {

    private final PermissionRepository permissions;

    public RelationalPermissionStore(PermissionRepository permissions) {
        this.permissions = permissions;
    }

    @Override
    public void grant(String subject, String documentId, PermissionType permission) {
        permissions.upsert(requireUser(subject), documentId, permission);
    }

    @Override
    public void revoke(String subject, String documentId) {
        permissions.delete(requireUser(subject), documentId);
    }

    @Override
    public List<Grant> listGrants(String documentId) {
        return permissions.findByDocument(documentId).stream()
                .map(g -> new Grant(Subjects.user(g.userId()), g.permission()))
                .toList();
    }

    @Override
    public void registerOwner(String documentId, String ownerId) {
        // documents.owner_id already grants OWNER in RelationalAuthorizationService.
    }

    @Override
    public void addMember(String container, String subject) {
        throw new UnsupportedSubjectException("Group/project membership");
    }

    @Override
    public void removeMember(String container, String subject) {
        throw new UnsupportedSubjectException("Group/project membership");
    }

    @Override
    public List<String> listMembers(String container) {
        throw new UnsupportedSubjectException("Group/project membership");
    }

    private static String requireUser(String subject) {
        if (!Subjects.isUser(subject)) {
            throw new UnsupportedSubjectException("Granting to " + subject);
        }
        return Subjects.userId(subject);
    }
}
