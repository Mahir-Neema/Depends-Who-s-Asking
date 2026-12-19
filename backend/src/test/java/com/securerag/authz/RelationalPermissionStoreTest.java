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
import static org.junit.jupiter.api.Assertions.assertThrows;

class RelationalPermissionStoreTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired PermissionRepository permissions;

    RelationalPermissionStore store;

    @BeforeEach
    void seed() {
        store = new RelationalPermissionStore(permissions);
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        documents.save(new Document("doc_1", "Doc 1", "admin", "tenant_1", null, "READY"));
    }

    @Test
    void grantsRevokesAndListsUserSubjects() {
        store.grant("user:alice", "doc_1", PermissionType.VIEWER);
        store.grant("user:alice", "doc_1", PermissionType.EDITOR);
        assertEquals(List.of(new Grant("user:alice", PermissionType.EDITOR)), store.listGrants("doc_1"));

        store.revoke("user:alice", "doc_1");
        assertEquals(List.of(), store.listGrants("doc_1"));
    }

    @Test
    void rejectsNonUserSubjectsAndMembership() {
        assertThrows(UnsupportedSubjectException.class,
                () -> store.grant("group:finance#member", "doc_1", PermissionType.VIEWER));
        assertThrows(UnsupportedSubjectException.class,
                () -> store.addMember("group:finance", "user:alice"));
        assertThrows(UnsupportedSubjectException.class, () -> store.listMembers("group:finance"));
    }

    @Test
    void subjectValidation() {
        assertEquals("user:alice", Subjects.requireSubject("user:alice"));
        assertEquals("group:finance#member", Subjects.requireSubject("group:finance#member"));
        assertEquals("project:apollo", Subjects.requireContainer("project:apollo"));
        assertThrows(InvalidSubjectException.class, () -> Subjects.requireSubject("group:finance"));
        assertThrows(InvalidSubjectException.class, () -> Subjects.requireSubject("user:al ice"));
        assertThrows(InvalidSubjectException.class, () -> Subjects.requireSubject("document:x"));
        assertThrows(InvalidSubjectException.class, () -> Subjects.requireContainer("user:alice"));
        assertThrows(InvalidSubjectException.class, () -> Subjects.requireSubject(null));
    }
}
