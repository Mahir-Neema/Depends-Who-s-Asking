package com.securerag.fga;

import com.securerag.authz.PermissionGrant;
import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionStore;
import com.securerag.authz.Subjects;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Copies documents.owner_id and the permissions table into OpenFGA tuples.
 * Run once per environment: AUTHZ_BACKEND=openfga SPRING_PROFILES_ACTIVE=fga-migrate.
 * Idempotent (tuple writes are read-before-write).
 */
@Component
@Profile("fga-migrate")
@Order(3)
public class FgaMigrationRunner implements CommandLineRunner, Ordered {

    @Override
    public int getOrder() {
        return 3;
    }

    private static final Logger log = LoggerFactory.getLogger(FgaMigrationRunner.class);

    private final DocumentRepository documents;
    private final PermissionRepository permissions;
    private final PermissionStore store;

    public FgaMigrationRunner(DocumentRepository documents, PermissionRepository permissions,
                              PermissionStore store) {
        this.documents = documents;
        this.permissions = permissions;
        this.store = store;
    }

    @Override
    public void run(String... args) {
        migrate();
    }

    public int migrate() {
        int count = 0;
        for (Document doc : documents.findAll()) {
            store.registerOwner(doc.id(), doc.ownerId());
            count++;
        }
        for (PermissionGrant grant : permissions.findAll()) {
            store.grant(Subjects.user(grant.userId()), grant.documentId(), grant.permission());
            count++;
        }
        log.info("migrated {} relationships into the authorization store", count);
        return count;
    }
}
