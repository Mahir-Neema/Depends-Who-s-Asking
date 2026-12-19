package com.securerag.seed;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionStore;
import com.securerag.authz.PermissionType;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.query.QueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Spec §12: Alice reaches Q3 only via group:finance; Bob edits the roadmap only via
 * project:apollo. Requires the 'seed' data. Run with
 * AUTHZ_BACKEND=openfga SPRING_PROFILES_ACTIVE=seed,seed-rebac.
 */
@Component
@Profile("seed-rebac")
@Order(2)
public class RebacDemoSeeder implements CommandLineRunner, Ordered {

    @Override
    public int getOrder() {
        return 2;
    }

    private static final Logger log = LoggerFactory.getLogger(RebacDemoSeeder.class);

    private final DocumentRepository documents;
    private final PermissionStore store;
    private final AuthorizationService authz;
    private final QueryService queryService;

    public RebacDemoSeeder(DocumentRepository documents, PermissionStore store,
                           AuthorizationService authz, QueryService queryService) {
        this.documents = documents;
        this.store = store;
        this.authz = authz;
        this.queryService = queryService;
    }

    @Override
    public void run(String... args) {
        seed();
    }

    public void seed() {
        var q3Opt = documents.findAll().stream().filter(d -> d.name().equals("q3-financials.txt")).findFirst();
        var roadmapOpt = documents.findAll().stream().filter(d -> d.name().equals("engineering-roadmap.txt")).findFirst();

        if (q3Opt.isEmpty() || roadmapOpt.isEmpty()) {
            log.warn("Seed documents not present yet, skipping RebacDemoSeeder");
            return;
        }

        Document q3 = q3Opt.get();
        Document roadmap = roadmapOpt.get();

        store.addMember("group:finance", "user:alice");
        store.grant("group:finance#member", q3.id(), PermissionType.VIEWER);
        store.revoke("user:alice", q3.id());

        store.addMember("project:apollo", "user:bob");
        store.grant("project:apollo#member", roadmap.id(), PermissionType.EDITOR);
        store.revoke("user:bob", roadmap.id());

        authz.invalidateAll();
        queryService.invalidateAll();
        log.info("Seeded ReBAC demo: alice→group:finance→{}, bob→project:apollo→{}", q3.id(), roadmap.id());
    }
}
