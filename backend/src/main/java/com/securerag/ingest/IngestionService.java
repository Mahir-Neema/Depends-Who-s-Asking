package com.securerag.ingest;

import com.securerag.ai.EmbeddingClient;
import com.securerag.chunk.ChunkRepository;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Synchronous ingestion pipeline (PRD §8.3). In Phase 4 a Kafka consumer calls
 * this same method; nothing else changes.
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final TextExtractor extractor;
    private final Chunker chunker;
    private final EmbeddingClient embeddings;
    private final ChunkRepository chunks;
    private final DocumentRepository documents;

    public IngestionService(TextExtractor extractor, Chunker chunker, EmbeddingClient embeddings,
                            ChunkRepository chunks, DocumentRepository documents) {
        this.extractor = extractor;
        this.chunker = chunker;
        this.embeddings = embeddings;
        this.chunks = chunks;
        this.documents = documents;
    }

    public void ingest(String documentId, String filename, byte[] bytes) {
        Document doc = documents.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown document: " + documentId));
        try {
            String text = extractor.extract(filename, bytes);
            List<String> parts = chunker.chunk(text);
            List<float[]> vectors = embeddings.embed(parts);
            chunks.saveAll(documentId, doc.tenantId(), parts, vectors);
            documents.updateStatus(documentId, "READY");
            log.info("ingested document={} chunks={}", documentId, parts.size());
        } catch (Exception e) {
            documents.updateStatus(documentId, "FAILED");
            throw new IngestionException(documentId, e);
        }
    }
}
