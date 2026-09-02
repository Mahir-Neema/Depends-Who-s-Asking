package com.securerag.chunk;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChunkRepository {

    private final JdbcTemplate jdbc;

    public ChunkRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void saveAll(String documentId, String tenantId,
                        List<String> contents, List<float[]> embeddings) {
        if (contents.size() != embeddings.size()) {
            throw new IllegalArgumentException("contents and embeddings size mismatch");
        }
        for (int i = 0; i < contents.size(); i++) {
            jdbc.update("""
                    INSERT INTO document_chunks (id, document_id, chunk_index, content, embedding, tenant_id)
                    VALUES (?, ?, ?, ?, CAST(? AS vector), ?)
                    """,
                    UUID.randomUUID().toString(), documentId, i, contents.get(i),
                    toVectorLiteral(embeddings.get(i)), tenantId);
        }
    }

    /**
     * Permission-aware vector search (PRD §11): the allowed-document filter is part
     * of the SQL, so unauthorized chunks are excluded before ranking. An empty
     * allowlist short-circuits to no results — never an unfiltered search.
     */
    public List<RetrievedChunk> searchAuthorized(float[] queryEmbedding,
                                                 Set<String> allowedDocumentIds, int k) {
        if (allowedDocumentIds.isEmpty()) {
            return List.of();
        }
        String vector = toVectorLiteral(queryEmbedding);
        return jdbc.query("""
                SELECT c.id, c.document_id, d.name AS document_name, c.content,
                       c.embedding <=> CAST(? AS vector) AS distance
                FROM document_chunks c
                JOIN documents d ON d.id = c.document_id
                WHERE c.document_id = ANY(?)
                ORDER BY c.embedding <=> CAST(? AS vector)
                LIMIT ?
                """,
                ps -> {
                    ps.setString(1, vector);
                    ps.setArray(2, ps.getConnection()
                            .createArrayOf("text", allowedDocumentIds.toArray()));
                    ps.setString(3, vector);
                    ps.setInt(4, k);
                },
                (rs, i) -> new RetrievedChunk(
                        rs.getString("id"), rs.getString("document_id"),
                        rs.getString("document_name"), rs.getString("content"),
                        rs.getDouble("distance")));
    }

    static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
