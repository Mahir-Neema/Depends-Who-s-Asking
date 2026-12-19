package com.securerag.fga;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenFgaClientTest {

    @Test
    void ensureStoreFindsAnExistingStoreByName() {
        String name = "store-" + UUID.randomUUID();
        OpenFgaClient a = new OpenFgaClient(OpenFgaTestSupport.url(), RestClient.builder());
        OpenFgaClient b = new OpenFgaClient(OpenFgaTestSupport.url(), RestClient.builder());
        assertEquals(a.ensureStore(name), b.ensureStore(name));
    }

    @Test
    void writeIsIdempotentAndCheckReflectsIt() {
        OpenFgaClient fga = OpenFgaTestSupport.freshClient();
        assertFalse(fga.check("user:alice", "viewer", "document:d1"));

        fga.write("user:alice", "viewer", "document:d1");
        fga.write("user:alice", "viewer", "document:d1"); // no error on duplicate
        assertTrue(fga.exists("user:alice", "viewer", "document:d1"));
        assertTrue(fga.check("user:alice", "viewer", "document:d1"));
    }

    @Test
    void deleteIsIdempotent() {
        OpenFgaClient fga = OpenFgaTestSupport.freshClient();
        fga.write("user:alice", "viewer", "document:d1");
        fga.delete("user:alice", "viewer", "document:d1");
        fga.delete("user:alice", "viewer", "document:d1"); // no error when absent
        assertFalse(fga.check("user:alice", "viewer", "document:d1"));
    }

    @Test
    void listObjectsAndReadObjectFollowTheModel() {
        OpenFgaClient fga = OpenFgaTestSupport.freshClient();
        fga.write("user:alice", "member", "group:finance");
        fga.write("group:finance#member", "viewer", "document:d1");
        fga.write("user:alice", "owner", "document:d2");

        assertEquals(List.of("document:d1", "document:d2"),
                fga.listObjects("document", "viewer", "user:alice").stream().sorted().toList());

        List<OpenFgaClient.TupleKey> tuples = fga.readObject("document:d1");
        assertEquals(1, tuples.size());
        assertEquals("group:finance#member", tuples.get(0).user());
        assertEquals("viewer", tuples.get(0).relation());
    }
}
