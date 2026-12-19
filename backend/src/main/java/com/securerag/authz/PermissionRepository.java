package com.securerag.authz;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class PermissionRepository {

    private static final RowMapper<PermissionGrant> MAPPER = (rs, i) -> new PermissionGrant(
            rs.getString("user_id"), rs.getString("document_id"),
            PermissionType.valueOf(rs.getString("permission")));

    private final JdbcTemplate jdbc;

    public PermissionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void upsert(String userId, String documentId, PermissionType permission) {
        jdbc.update("""
                INSERT INTO permissions (user_id, document_id, permission) VALUES (?, ?, ?)
                ON CONFLICT (user_id, document_id) DO UPDATE SET permission = EXCLUDED.permission
                """, userId, documentId, permission.name());
    }

    public void delete(String userId, String documentId) {
        jdbc.update("DELETE FROM permissions WHERE user_id = ? AND document_id = ?", userId, documentId);
    }

    public List<PermissionGrant> findByDocument(String documentId) {
        return jdbc.query("""
                SELECT user_id, document_id, permission FROM permissions
                WHERE document_id = ? ORDER BY user_id
                """, MAPPER, documentId);
    }

    public List<PermissionGrant> findAll() {
        return jdbc.query("""
                SELECT user_id, document_id, permission FROM permissions
                ORDER BY document_id, user_id
                """, MAPPER);
    }
}
