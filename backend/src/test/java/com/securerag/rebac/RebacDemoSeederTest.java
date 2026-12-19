package com.securerag.rebac;

import com.securerag.IntegrationTest;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.fga.OpenFgaClient;
import com.securerag.fga.OpenFgaTestSupport;
import com.securerag.seed.DemoSeeder;
import com.securerag.seed.RebacDemoSeeder;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles({"seed", "seed-rebac"})
@TestPropertySource(properties = "securerag.authz.backend=openfga")
class RebacDemoSeederTest extends IntegrationTest {

    static final String STORE = "test-" + UUID.randomUUID();

    @DynamicPropertySource
    static void openFgaProperties(DynamicPropertyRegistry registry) {
        registry.add("securerag.openfga.url", OpenFgaTestSupport::url);
        registry.add("securerag.openfga.store-name", () -> STORE);
    }

    @Autowired DemoSeeder demoSeeder;
    @Autowired RebacDemoSeeder rebacSeeder;
    @Autowired DocumentRepository documents;
    @Autowired OpenFgaClient fga;
    @Autowired @Qualifier("baseAuthorizationService") AuthorizationService authz;

    @Test
    void aliceReachesQ3OnlyThroughFinanceAndBobEditsRoadmapThroughApollo() throws Exception {
        demoSeeder.run();
        rebacSeeder.seed();
        rebacSeeder.seed(); // idempotent

        Document q3 = documents.findAll().stream()
                .filter(d -> d.name().equals("q3-financials.txt")).findFirst().orElseThrow();
        Document roadmap = documents.findAll().stream()
                .filter(d -> d.name().equals("engineering-roadmap.txt")).findFirst().orElseThrow();

        assertTrue(authz.checkPermission("alice", q3.id(), PermissionType.VIEWER));
        assertFalse(fga.exists("user:alice", "viewer", "document:" + q3.id()),
                "alice's direct grant must be gone — access flows through group:finance");
        assertFalse(authz.checkPermission("bob", q3.id(), PermissionType.VIEWER));
        assertTrue(authz.checkPermission("bob", roadmap.id(), PermissionType.EDITOR));
        assertFalse(authz.checkPermission("alice", roadmap.id(), PermissionType.VIEWER));
        assertTrue(authz.checkPermission("charlie", q3.id(), PermissionType.OWNER));
    }
}
