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
}
