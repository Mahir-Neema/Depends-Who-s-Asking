package com.securerag.authz;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service("baseAuthorizationService")
@ConditionalOnProperty(name = "securerag.authz.backend", havingValue = "relational", matchIfMissing = true)
public class RelationalAuthorizationService implements AuthorizationService {

    private final JdbcTemplate jdbc;

    public RelationalAuthorizationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean checkPermission(String userId, String documentId, PermissionType required) {
        Integer owned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM documents WHERE id = ? AND owner_id = ?",
                Integer.class, documentId, userId);
        if (owned != null && owned > 0) {
            return true;
        }
        List<String> grants = jdbc.queryForList(
                "SELECT permission FROM permissions WHERE user_id = ? AND document_id = ?",
                String.class, userId, documentId);
        return grants.stream()
                .map(PermissionType::valueOf)
                .anyMatch(granted -> granted.atLeast(required));
    }

    @Override
    public Set<String> listAccessibleDocumentIds(String userId) {
        return new HashSet<>(jdbc.queryForList("""
                SELECT id FROM documents WHERE owner_id = ?
                UNION
                SELECT document_id FROM permissions WHERE user_id = ?
                """, String.class, userId, userId));
    }
}
