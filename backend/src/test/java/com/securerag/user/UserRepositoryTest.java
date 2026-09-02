package com.securerag.user;

import com.securerag.IntegrationTest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserRepositoryTest extends IntegrationTest {

    @Autowired UserRepository users;

    @Test
    void saveAndFindRoundTrip() {
        User alice = new User("alice", "Alice", "alice@example.com", "USER", "tenant_1");
        users.save(alice);
        assertEquals(Optional.of(alice), users.findById("alice"));
        assertEquals(1, users.findAll().size());
    }

    @Test
    void findMissingUserReturnsEmpty() {
        assertTrue(users.findById("nobody").isEmpty());
    }

    @Test
    void saveIsUpsert() {
        users.save(new User("alice", "Alice", "a@example.com", "USER", "tenant_1"));
        users.save(new User("alice", "Alice Smith", "a@example.com", "ADMIN", "tenant_1"));
        assertEquals("Alice Smith", users.findById("alice").orElseThrow().name());
        assertEquals("ADMIN", users.findById("alice").orElseThrow().role());
    }
}
