package com.securerag.ingest;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class Chunker {

    private final Encoding encoding = Encodings.newDefaultEncodingRegistry()
            .getEncoding(EncodingType.CL100K_BASE);
    private final int chunkSize;
    private final int overlap;

    public Chunker(@Value("${securerag.chunk-size:800}") int chunkSize,
                   @Value("${securerag.chunk-overlap:100}") int overlap) {
        if (overlap >= chunkSize) {
            throw new IllegalArgumentException("overlap must be smaller than chunk size");
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public List<String> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        IntArrayList tokens = encoding.encode(text);
        if (tokens.size() <= chunkSize) {
            return List.of(text);
        }
        List<String> chunks = new ArrayList<>();
        int step = chunkSize - overlap;
        for (int start = 0; start < tokens.size(); start += step) {
            int end = Math.min(start + chunkSize, tokens.size());
            IntArrayList window = new IntArrayList(end - start);
            for (int i = start; i < end; i++) {
                window.add(tokens.get(i));
            }
            chunks.add(encoding.decode(window));
            if (end == tokens.size()) {
                break;
            }
        }
        return chunks;
    }
}
