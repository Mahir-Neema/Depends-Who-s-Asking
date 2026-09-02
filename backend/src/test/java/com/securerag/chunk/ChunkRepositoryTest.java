package com.securerag.chunk;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkRepositoryTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired ChunkRepository chunks;

    /** A 1536-dim unit vector with a single hot dimension — easy to reason about cosine distance. */
    private static float[] vec(int hotIndex) {
        float[] v = new float[1536];
        v[hotIndex] = 1.0f;
        return v;
    }

    @BeforeEach
    void seed() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        documents.save(new Document("doc_a", "Doc A", "admin", "tenant_1", null, "READY"));
        documents.save(new Document("doc_b", "Doc B", "admin", "tenant_1", null, "READY"));
        chunks.saveAll("doc_a", "tenant_1",
                List.of("a-chunk-0", "a-chunk-1"), List.of(vec(0), vec(1)));
        chunks.saveAll("doc_b", "tenant_1",
                List.of("b-chunk-0"), List.of(vec(2)));
    }

    @Test
    void ranksNearestChunkFirst() {
        List<RetrievedChunk> result = chunks.searchAuthorized(vec(1), Set.of("doc_a", "doc_b"), 10);
        assertEquals(3, result.size());
        assertEquals("a-chunk-1", result.get(0).content());
        assertTrue(result.get(0).distance() < result.get(1).distance());
        assertEquals("Doc A", result.get(0).documentName());
    }

    @Test
    void neverReturnsChunksOutsideTheAllowedSet() {
        List<RetrievedChunk> result = chunks.searchAuthorized(vec(2), Set.of("doc_a"), 10);
        assertTrue(result.stream().allMatch(c -> c.documentId().equals("doc_a")),
                "doc_b chunk leaked into results despite not being allowed");
    }

    @Test
    void emptyAllowedSetReturnsEmptyResults() {
        assertEquals(List.of(), chunks.searchAuthorized(vec(0), Set.of(), 10));
    }

    @Test
    void respectsTopKLimit() {
        assertEquals(1, chunks.searchAuthorized(vec(0), Set.of("doc_a", "doc_b"), 1).size());
    }
}
