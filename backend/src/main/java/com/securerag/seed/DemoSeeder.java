package com.securerag.seed;

import com.securerag.authz.PermissionStore;
import com.securerag.authz.PermissionType;
import com.securerag.authz.Subjects;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.document.DocumentService;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Demo scenario from PRD §20. Run with SPRING_PROFILES_ACTIVE=seed. */
@Component
@Profile("seed")
@Order(1)
public class DemoSeeder implements CommandLineRunner, Ordered {

    @Override
    public int getOrder() {
        return 1;
    }

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final UserRepository users;
    private final DocumentRepository documents;
    private final DocumentService documentService;
    private final PermissionStore store;

    public DemoSeeder(UserRepository users, DocumentRepository documents,
                      DocumentService documentService, PermissionStore store) {
        this.users = users;
        this.documents = documents;
        this.documentService = documentService;
        this.store = store;
    }

    @Override
    public void run(String... args) throws Exception {
        if (users.findById("admin").isPresent()
                && documents.findAll().stream().anyMatch(d -> d.name().equals("q3-financials.txt"))
                && documents.findAll().stream().anyMatch(d -> d.name().equals("engineering-roadmap.txt"))) {
            log.info("Seed data already present, skipping");
            return;
        }
        if (users.findById("admin").isEmpty()) {
            users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
            users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
            users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
            users.save(new User("charlie", "Charlie", "charlie@example.com", "USER", "tenant_1"));
        }
        User admin = users.findById("admin").orElseThrow();

        if (documents.findAll().stream().noneMatch(d -> d.name().equals("q3-financials.txt"))) {
            Document q3 = documentService.upload(admin, "q3-financials.txt",
                    resource("seed/q3-financials.txt"));
            store.grant(Subjects.user("alice"), q3.id(), PermissionType.VIEWER);
            store.grant(Subjects.user("charlie"), q3.id(), PermissionType.OWNER);
            log.info("Seeded q3={}", q3.id());
        }

        if (documents.findAll().stream().noneMatch(d -> d.name().equals("engineering-roadmap.txt"))) {
            Document roadmap = documentService.upload(admin, "engineering-roadmap.txt",
                    resource("seed/engineering-roadmap.txt"));
            store.grant(Subjects.user("bob"), roadmap.id(), PermissionType.VIEWER);
            log.info("Seeded roadmap={}", roadmap.id());
        }
    }

    private byte[] resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return in.readAllBytes();
        }
    }
}
