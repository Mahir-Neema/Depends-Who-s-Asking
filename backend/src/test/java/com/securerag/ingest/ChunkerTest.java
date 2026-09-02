package com.securerag.ingest;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkerTest {

    private final Chunker chunker = new Chunker(10, 3);
    private final Encoding enc = Encodings.newDefaultEncodingRegistry()
            .getEncoding(EncodingType.CL100K_BASE);

    @Test
    void shortTextIsReturnedAsSingleUnmodifiedChunk() {
        assertEquals(List.of("hello world"), chunker.chunk("hello world"));
    }

    @Test
    void longTextSplitsIntoChunksWithinTokenBudget() {
        String text = String.join(" ", Collections.nCopies(30, "alpha"));
        List<String> chunks = chunker.chunk(text);
        assertTrue(chunks.size() > 1, "expected multiple chunks");
        for (String chunk : chunks) {
            assertTrue(enc.encode(chunk).size() <= 10,
                    "chunk exceeds 10 tokens: " + chunk);
        }
    }

    @Test
    void consecutiveChunksOverlap() {
        String text = String.join(" ", Collections.nCopies(30, "alpha"));
        List<String> chunks = chunker.chunk(text);
        String tailOfFirst = decodeLastTokens(chunks.get(0), 3);
        assertTrue(chunks.get(1).startsWith(tailOfFirst),
                "chunk 2 should start with the last 3 tokens of chunk 1");
    }

    @Test
    void blankTextYieldsNoChunks() {
        assertEquals(List.of(), chunker.chunk("   \n  "));
    }

    private String decodeLastTokens(String s, int n) {
        IntArrayList tokens = enc.encode(s);
        IntArrayList tail = new IntArrayList();
        for (int i = Math.max(0, tokens.size() - n); i < tokens.size(); i++) {
            tail.add(tokens.get(i));
        }
        return enc.decode(tail);
    }
}
