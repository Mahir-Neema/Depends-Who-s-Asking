package com.securerag.fga;

import com.securerag.authz.Grant;
import com.securerag.authz.PermissionStore;
import com.securerag.authz.PermissionType;
import java.util.List;

public class OpenFgaPermissionStore implements PermissionStore {

    private static final String DOCUMENT_PREFIX = "document:";

    private final OpenFgaClient client;

    public OpenFgaPermissionStore(OpenFgaClient client) {
        this.client = client;
    }

    @Override
    public void grant(String subject, String documentId, PermissionType permission) {
        String object = DOCUMENT_PREFIX + documentId;
        for (PermissionType other : PermissionType.values()) {
            if (other != permission) {
                client.delete(subject, FgaModel.relationFor(other), object);
            }
        }
        client.write(subject, FgaModel.relationFor(permission), object);
    }

    @Override
    public void revoke(String subject, String documentId) {
        String object = DOCUMENT_PREFIX + documentId;
        for (PermissionType level : PermissionType.values()) {
            client.delete(subject, FgaModel.relationFor(level), object);
        }
    }

    @Override
    public List<Grant> listGrants(String documentId) {
        return client.readObject(DOCUMENT_PREFIX + documentId).stream()
                .flatMap(tuple -> FgaModel.permissionFor(tuple.relation())
                        .map(p -> new Grant(tuple.user(), p)).stream())
                .toList();
    }

    @Override
    public void registerOwner(String documentId, String ownerId) {
        client.write("user:" + ownerId, "owner", DOCUMENT_PREFIX + documentId);
    }

    @Override
    public void addMember(String container, String subject) {
        client.write(subject, "member", container);
    }

    @Override
    public void removeMember(String container, String subject) {
        client.delete(subject, "member", container);
    }

    @Override
    public List<String> listMembers(String container) {
        return client.readObject(container).stream()
                .filter(tuple -> "member".equals(tuple.relation()))
                .map(OpenFgaClient.TupleKey::user)
                .sorted()
                .toList();
    }
}
