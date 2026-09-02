package com.securerag.ai;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FakeEmbeddingClientTest {

    private final FakeEmbeddingClient client = new FakeEmbeddingClient();

    @Test
    void producesDeterministic1536DimUnitVectors() {
        float[] a1 = client.embedOne("hello");
        float[] a2 = client.embedOne("hello");
        assertEquals(1536, a1.length);
        assertArrayEquals(a1, a2, 0.0f);

        double norm = 0;
        for (float v : a1) norm += v * v;
        assertEquals(1.0, Math.sqrt(norm), 1e-3);
    }

    @Test
    void differentTextsGetDifferentVectors() {
        assertFalse(java.util.Arrays.equals(client.embedOne("hello"), client.embedOne("goodbye")));
    }

    @Test
    void batchPreservesOrder() {
        List<float[]> batch = client.embed(List.of("one", "two"));
        assertArrayEquals(client.embedOne("one"), batch.get(0), 0.0f);
        assertArrayEquals(client.embedOne("two"), batch.get(1), 0.0f);
    }
}
