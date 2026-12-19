package com.securerag.authz;

import java.util.List;

/**
 * Management side of authorization (who is granted what). Kept separate from
 * {@link AuthorizationService} so the RAG path never depends on management code.
 */
public interface PermissionStore {

    void grant(String subject, String documentId, PermissionType permission);

    void revoke(String subject, String documentId);

    List<Grant> listGrants(String documentId);

    void registerOwner(String documentId, String ownerId);

    void addMember(String container, String subject);

    void removeMember(String container, String subject);

    List<String> listMembers(String container);
}
