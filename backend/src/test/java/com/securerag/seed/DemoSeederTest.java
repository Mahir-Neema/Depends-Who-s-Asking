package com.securerag.seed;

import com.securerag.IntegrationTest;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.document.DocumentRepository;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles("seed")
class DemoSeederTest extends IntegrationTest {

    @Autowired DemoSeeder seeder;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired AuthorizationService authz;

    @Test
    void seedsUsersDocumentsAndPermissionsIdempotently() throws Exception {
        seeder.run();
        seeder.run(); // second run must not duplicate anything

        assertEquals(4, users.findAll().size());
        assertEquals(2, documents.findAll().size());

        String q3Id = documents.findAll().stream()
                .filter(d -> d.name().equals("q3-financials.txt")).findFirst().orElseThrow().id();
        String roadmapId = documents.findAll().stream()
                .filter(d -> d.name().equals("engineering-roadmap.txt")).findFirst().orElseThrow().id();

        assertTrue(authz.checkPermission("alice", q3Id, PermissionType.VIEWER));
        assertFalse(authz.checkPermission("bob", q3Id, PermissionType.VIEWER));
        assertTrue(authz.checkPermission("bob", roadmapId, PermissionType.VIEWER));
        assertFalse(authz.checkPermission("alice", roadmapId, PermissionType.VIEWER));
        assertTrue(authz.checkPermission("charlie", q3Id, PermissionType.OWNER));
        assertTrue(documents.findAll().stream().allMatch(d -> d.status().equals("READY")));
    }
}
