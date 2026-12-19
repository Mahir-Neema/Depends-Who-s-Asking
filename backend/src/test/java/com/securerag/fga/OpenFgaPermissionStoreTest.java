package com.securerag.fga;

import com.securerag.authz.Grant;
import com.securerag.authz.PermissionType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenFgaPermissionStoreTest {

    OpenFgaClient fga;
    OpenFgaPermissionStore store;
    OpenFgaAuthorizationService authz;

    @BeforeEach
    void freshStore() {
        fga = OpenFgaTestSupport.freshClient();
        store = new OpenFgaPermissionStore(fga);
        authz = new OpenFgaAuthorizationService(fga);
    }

    @Test
    void grantReplacesThePreviousLevelForTheSameSubject() {
        store.grant("user:alice", "doc_1", PermissionType.VIEWER);
        store.grant("user:alice", "doc_1", PermissionType.EDITOR);
        assertEquals(List.of(new Grant("user:alice", PermissionType.EDITOR)), store.listGrants("doc_1"));
        assertFalse(fga.exists("user:alice", "viewer", "document:doc_1"));

        store.revoke("user:alice", "doc_1");
        assertEquals(List.of(), store.listGrants("doc_1"));
    }

    @Test
    void registerOwnerGivesOwnerPermission() {
        store.registerOwner("doc_1", "admin");
        assertTrue(authz.checkPermission("admin", "doc_1", PermissionType.OWNER));
        assertEquals(List.of(new Grant("user:admin", PermissionType.OWNER)), store.listGrants("doc_1"));
    }

    @Test
    void groupGrantsAndMembershipRoundTrip() {
        store.addMember("group:finance", "user:alice");
        store.addMember("group:finance", "user:alice"); // idempotent
        store.grant("group:finance#member", "doc_q3", PermissionType.VIEWER);

        assertEquals(List.of("user:alice"), store.listMembers("group:finance"));
        assertEquals(List.of(new Grant("group:finance#member", PermissionType.VIEWER)), store.listGrants("doc_q3"));
        assertTrue(authz.checkPermission("alice", "doc_q3", PermissionType.VIEWER));

        store.removeMember("group:finance", "user:alice");
        assertEquals(List.of(), store.listMembers("group:finance"));
        assertFalse(authz.checkPermission("alice", "doc_q3", PermissionType.VIEWER));
    }
}
