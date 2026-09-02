package com.securerag.seed;

import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionType;
import com.securerag.document.Document;
import com.securerag.document.DocumentService;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Demo scenario from PRD §20. Run with SPRING_PROFILES_ACTIVE=seed. */
@Component
@Profile("seed")
public class DemoSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final UserRepository users;
    private final DocumentService documentService;
    private final PermissionRepository permissions;

    public DemoSeeder(UserRepository users, DocumentService documentService,
                      PermissionRepository permissions) {
        this.users = users;
        this.documentService = documentService;
        this.permissions = permissions;
    }

    @Override
    public void run(String... args) throws Exception {
        if (users.findById("admin").isPresent()) {
            log.info("Seed data already present, skipping");
            return;
        }
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
        users.save(new User("charlie", "Charlie", "charlie@example.com", "USER", "tenant_1"));
        User admin = users.findById("admin").orElseThrow();

        Document q3 = documentService.upload(admin, "q3-financials.txt",
                resource("seed/q3-financials.txt"));
        Document roadmap = documentService.upload(admin, "engineering-roadmap.txt",
                resource("seed/engineering-roadmap.txt"));

        permissions.upsert("alice", q3.id(), PermissionType.VIEWER);
        permissions.upsert("charlie", q3.id(), PermissionType.OWNER);
        permissions.upsert("bob", roadmap.id(), PermissionType.VIEWER);
        log.info("Seeded demo data: q3={} roadmap={}", q3.id(), roadmap.id());
    }

    private byte[] resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return in.readAllBytes();
        }
    }
}
