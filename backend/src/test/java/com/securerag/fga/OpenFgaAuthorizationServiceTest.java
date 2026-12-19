package com.securerag.fga;

import com.securerag.authz.PermissionType;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenFgaAuthorizationServiceTest {

    OpenFgaClient fga;
    OpenFgaAuthorizationService authz;

    @BeforeEach
    void freshStore() {
        fga = OpenFgaTestSupport.freshClient();
        authz = new OpenFgaAuthorizationService(fga);
    }

    @Test
    void directViewerCanViewButNotEdit() {
        fga.write("user:alice", "viewer", "document:doc_1");
        assertTrue(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertFalse(authz.checkPermission("alice", "doc_1", PermissionType.EDITOR));
        assertFalse(authz.checkPermission("alice", "doc_1", PermissionType.OWNER));
    }

    @Test
    void higherRelationsImplyLowerOnes() {
        fga.write("user:alice", "editor", "document:doc_1");
        fga.write("user:bob", "owner", "document:doc_2");
        assertTrue(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertTrue(authz.checkPermission("bob", "doc_2", PermissionType.EDITOR));
        assertTrue(authz.checkPermission("bob", "doc_2", PermissionType.VIEWER));
    }

    @Test
    void noRelationMeansNoAccess() {
        assertFalse(authz.checkPermission("bob", "doc_1", PermissionType.VIEWER));
        assertEquals(Set.of(), authz.listAccessibleDocumentIds("bob"));
    }

    @Test
    void groupMembershipGrantsAccessThroughTheGroup() {
        fga.write("user:alice", "member", "group:finance");
        fga.write("group:finance#member", "viewer", "document:doc_q3");
        assertTrue(authz.checkPermission("alice", "doc_q3", PermissionType.VIEWER));
        assertFalse(authz.checkPermission("bob", "doc_q3", PermissionType.VIEWER));
        assertEquals(Set.of("doc_q3"), authz.listAccessibleDocumentIds("alice"));
    }

    @Test
    void projectMembershipCanBeNestedThroughGroups() {
        fga.write("user:carol", "member", "group:platform");
        fga.write("group:platform#member", "member", "project:apollo");
        fga.write("project:apollo#member", "editor", "document:doc_roadmap");
        assertTrue(authz.checkPermission("carol", "doc_roadmap", PermissionType.EDITOR));
        assertTrue(authz.checkPermission("carol", "doc_roadmap", PermissionType.VIEWER));
        assertFalse(authz.checkPermission("carol", "doc_roadmap", PermissionType.OWNER));
    }

    @Test
    void accessibleDocumentsCombineDirectAndInheritedAccess() {
        fga.write("user:alice", "owner", "document:doc_1");
        fga.write("user:alice", "member", "group:finance");
        fga.write("group:finance#member", "viewer", "document:doc_2");
        assertEquals(Set.of("doc_1", "doc_2"), authz.listAccessibleDocumentIds("alice"));
    }
}
