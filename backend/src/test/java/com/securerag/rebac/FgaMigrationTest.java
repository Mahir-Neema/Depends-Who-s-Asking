package com.securerag.rebac;

import com.securerag.IntegrationTest;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionType;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.fga.FgaMigrationRunner;
import com.securerag.fga.OpenFgaTestSupport;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles("fga-migrate")
@TestPropertySource(properties = "securerag.authz.backend=openfga")
class FgaMigrationTest extends IntegrationTest {

    static final String STORE = "test-" + UUID.randomUUID();

    @DynamicPropertySource
    static void openFgaProperties(DynamicPropertyRegistry registry) {
        registry.add("securerag.openfga.url", OpenFgaTestSupport::url);
        registry.add("securerag.openfga.store-name", () -> STORE);
    }

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired PermissionRepository permissions;
    @Autowired FgaMigrationRunner migration;
    @Autowired @Qualifier("baseAuthorizationService") AuthorizationService authz;

    @Test
    void copiesOwnersAndGrantsIntoOpenFgaIdempotently() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
        String docId = "doc_" + UUID.randomUUID();
        documents.save(new Document(docId, "q3.txt", "admin", "tenant_1", null, "READY"));
        permissions.upsert("alice", docId, PermissionType.VIEWER);
        permissions.upsert("bob", docId, PermissionType.EDITOR);

        assertEquals(3, migration.migrate());
        assertEquals(3, migration.migrate()); // second run: same result, no errors

        assertTrue(authz.checkPermission("admin", docId, PermissionType.OWNER));
        assertTrue(authz.checkPermission("alice", docId, PermissionType.VIEWER));
        assertFalse(authz.checkPermission("alice", docId, PermissionType.EDITOR));
        assertTrue(authz.checkPermission("bob", docId, PermissionType.EDITOR));
    }
}
