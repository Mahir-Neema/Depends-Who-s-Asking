package com.securerag.fga;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Zanzibar-style implementation of the PRD §13 seam. The RAG layer calls the
 * same two methods it always did; group/project inheritance lives in the model.
 */
public class OpenFgaAuthorizationService implements AuthorizationService {

    private static final String DOCUMENT_PREFIX = "document:";

    private final OpenFgaClient client;

    public OpenFgaAuthorizationService(OpenFgaClient client) {
        this.client = client;
    }

    @Override
    public boolean checkPermission(String userId, String documentId, PermissionType required) {
        return client.check("user:" + userId, FgaModel.relationFor(required), DOCUMENT_PREFIX + documentId);
    }

    @Override
    public Set<String> listAccessibleDocumentIds(String userId) {
        return client.listObjects("document", "viewer", "user:" + userId).stream()
                .map(object -> object.substring(DOCUMENT_PREFIX.length()))
                .collect(Collectors.toSet());
    }
}
