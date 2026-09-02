package com.securerag.document;

import com.securerag.IntegrationTest;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DocumentRepositoryTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;

    @BeforeEach
    void createOwner() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
    }

    @Test
    void saveFindAndUpdateStatus() {
        Document doc = new Document("doc_1", "Q3 Financials", "admin", "tenant_1", "/tmp/doc_1", "PENDING");
        documents.save(doc);
        assertEquals(doc, documents.findById("doc_1").orElseThrow());

        documents.updateStatus("doc_1", "READY");
        assertEquals("READY", documents.findById("doc_1").orElseThrow().status());
        assertEquals(1, documents.findAll().size());
    }
}
