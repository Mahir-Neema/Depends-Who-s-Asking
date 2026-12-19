package com.securerag.authz;

import java.util.Set;

/**
 * Authorization seam (PRD §13). The MVP backs this with the relational permissions
 * table; a future ReBAC engine (OpenFGA/SpiceDB) replaces the implementation
 * without changes to the RAG query layer.
 */
public interface AuthorizationService {

    boolean checkPermission(String userId, String documentId, PermissionType required);

    Set<String> listAccessibleDocumentIds(String userId);

    /** Called after a permission change for this user/document. No-op unless a cache wraps this service. */
    default void invalidate(String userId, String documentId) {
    }

    /** Called after a change with broad or unknown blast radius (Phase 5 group membership). */
    default void invalidateAll() {
    }
}
