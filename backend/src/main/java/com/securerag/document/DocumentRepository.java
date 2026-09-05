package com.securerag.document;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentRepository {

    private static final RowMapper<Document> MAPPER = (rs, i) -> new Document(
            rs.getString("id"), rs.getString("name"), rs.getString("owner_id"),
            rs.getString("tenant_id"), rs.getString("storage_path"), rs.getString("status"));

    private final JdbcTemplate jdbc;

    public DocumentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(Document d) {
        jdbc.update("""
                INSERT INTO documents (id, name, owner_id, tenant_id, storage_path, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """, d.id(), d.name(), d.ownerId(), d.tenantId(), d.storagePath(), d.status());
    }

    public Optional<Document> findById(String id) {
        return jdbc.query("""
                SELECT id, name, owner_id, tenant_id, storage_path, status
                FROM documents WHERE id = ?
                """, MAPPER, id).stream().findFirst();
    }

    public List<Document> findAll() {
        return jdbc.query("""
                SELECT id, name, owner_id, tenant_id, storage_path, status
                FROM documents ORDER BY created_at
                """, MAPPER);
    }

    public void updateStatus(String id, String status) {
        jdbc.update("UPDATE documents SET status = ? WHERE id = ?", status, id);
    }

    public void deleteById(String id) {
        jdbc.update("DELETE FROM document_chunks WHERE document_id = ?", id);
        jdbc.update("DELETE FROM permissions WHERE document_id = ?", id);
        jdbc.update("DELETE FROM documents WHERE id = ?", id);
    }
}
