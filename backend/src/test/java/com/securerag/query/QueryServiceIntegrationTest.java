package com.securerag.query;

import com.securerag.IntegrationTest;
import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionType;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.ingest.IngestionService;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueryServiceIntegrationTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired PermissionRepository permissions;
    @Autowired IngestionService ingestion;
    @Autowired QueryService queryService;

    @BeforeEach
    void seed() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
        documents.save(new Document("doc_q3", "Q3 Financials", "admin", "tenant_1", null, "PENDING"));
        ingestion.ingest("doc_q3", "q3.txt",
                "Q3 revenue was $42M.".getBytes(StandardCharsets.UTF_8));
        permissions.upsert("alice", "doc_q3", PermissionType.VIEWER);
    }

    @Test
    void authorizedUserGetsAnswerWithSources() {
        QueryResult result = queryService.answer("alice", "Q3 revenue was $42M.");
        assertEquals(List.of(new Source("doc_q3", "Q3 Financials")), result.sources());
        assertTrue(result.debug().authorizedChunks() >= 1);
    }

    @Test
    void unauthorizedUserGetsNoAccessAnswerAndNoSources() {
        QueryResult result = queryService.answer("bob", "Q3 revenue was $42M.");
        assertEquals(QueryService.NO_ACCESS_ANSWER, result.answer());
        assertEquals(List.of(), result.sources());
        assertEquals(0, result.debug().authorizedChunks());
    }
}
