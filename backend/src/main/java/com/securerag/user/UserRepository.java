package com.securerag.user;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final RowMapper<User> MAPPER = (rs, i) -> new User(
            rs.getString("id"), rs.getString("name"), rs.getString("email"),
            rs.getString("role"), rs.getString("tenant_id"));

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(User u) {
        jdbc.update("""
                INSERT INTO users (id, name, email, role, tenant_id) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE
                SET name = EXCLUDED.name, email = EXCLUDED.email, role = EXCLUDED.role
                """, u.id(), u.name(), u.email(), u.role(), u.tenantId());
    }

    public Optional<User> findById(String id) {
        return jdbc.query("SELECT id, name, email, role, tenant_id FROM users WHERE id = ?", MAPPER, id)
                .stream().findFirst();
    }

    public List<User> findAll() {
        return jdbc.query("SELECT id, name, email, role, tenant_id FROM users ORDER BY id", MAPPER);
    }
}
