package com.securerag.authz;

public record PermissionGrant(String userId, String documentId, PermissionType permission) {
}
