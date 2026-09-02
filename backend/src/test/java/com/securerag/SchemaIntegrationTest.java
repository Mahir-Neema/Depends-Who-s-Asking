package com.securerag;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaIntegrationTest extends IntegrationTest {

    @Test
    void allTablesExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class);
        assertTrue(tables.containsAll(
                List.of("users", "documents", "document_chunks", "permissions")),
                "missing tables, found: " + tables);
    }

    @Test
    void vectorExtensionInstalled() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pg_extension WHERE extname = 'vector'", Integer.class);
        assertEquals(1, count);
    }
}
