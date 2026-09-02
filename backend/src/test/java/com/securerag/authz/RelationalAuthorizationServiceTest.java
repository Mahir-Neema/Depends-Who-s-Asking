package com.securerag.authz;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelationalAuthorizationServiceTest extends IntegrationTest {

    @Autowired AuthorizationService authz;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired PermissionRepository permissions;

    @BeforeEach
    void seed() {
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
        users.save(new User("carol", "Carol", "carol@example.com", "USER", "tenant_1"));
        documents.save(new Document("doc_1", "Doc 1", "carol", "tenant_1", null, "READY"));
        documents.save(new Document("doc_2", "Doc 2", "carol", "tenant_1", null, "READY"));
    }

    @Test
    void viewerGrantAllowsViewingButNotEditing() {
        permissions.upsert("alice", "doc_1", PermissionType.VIEWER);
        assertTrue(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertFalse(authz.checkPermission("alice", "doc_1", PermissionType.EDITOR));
        assertFalse(authz.checkPermission("alice", "doc_1", PermissionType.OWNER));
    }

    @Test
    void higherGrantsImplyLowerOnes() {
        permissions.upsert("alice", "doc_1", PermissionType.EDITOR);
        assertTrue(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        permissions.upsert("bob", "doc_1", PermissionType.OWNER);
        assertTrue(authz.checkPermission("bob", "doc_1", PermissionType.EDITOR));
    }

    @Test
    void noGrantMeansNoAccess() {
        assertFalse(authz.checkPermission("bob", "doc_1", PermissionType.VIEWER));
    }

    @Test
    void documentOwnerImplicitlyHasOwnerPermission() {
        assertTrue(authz.checkPermission("carol", "doc_1", PermissionType.OWNER));
    }

    @Test
    void accessibleDocumentsAreOwnedPlusGranted() {
        permissions.upsert("alice", "doc_2", PermissionType.VIEWER);
        assertEquals(Set.of("doc_2"), authz.listAccessibleDocumentIds("alice"));
        assertEquals(Set.of("doc_1", "doc_2"), authz.listAccessibleDocumentIds("carol"));
        assertEquals(Set.of(), authz.listAccessibleDocumentIds("bob"));
    }
}
