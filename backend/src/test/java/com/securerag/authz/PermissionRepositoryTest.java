package com.securerag.authz;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionRepositoryTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired PermissionRepository permissions;

    @BeforeEach
    void seed() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        documents.save(new Document("doc_1", "Doc 1", "admin", "tenant_1", null, "READY"));
    }

    @Test
    void upsertInsertsThenOverwrites() {
        permissions.upsert("alice", "doc_1", PermissionType.VIEWER);
        permissions.upsert("alice", "doc_1", PermissionType.EDITOR);
        assertEquals(
                List.of(new PermissionGrant("alice", "doc_1", PermissionType.EDITOR)),
                permissions.findByDocument("doc_1"));
    }

    @Test
    void deleteRemovesGrant() {
        permissions.upsert("alice", "doc_1", PermissionType.VIEWER);
        permissions.delete("alice", "doc_1");
        assertTrue(permissions.findByDocument("doc_1").isEmpty());
    }
}
