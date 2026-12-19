package com.securerag.fga;

import com.securerag.authz.PermissionType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FgaModelTest {

    @Test
    void modelJsonDeclaresAllFourTypes() throws Exception {
        JsonNode model = new ObjectMapper().readTree(FgaModel.json());
        assertEquals("1.1", model.get("schema_version").asText());
        List<String> types = new ArrayList<>();
        model.get("type_definitions").forEach(t -> types.add(t.get("type").asText()));
        assertEquals(List.of("user", "group", "project", "document"), types);
        JsonNode document = model.get("type_definitions").get(3).get("relations");
        assertTrue(document.has("owner") && document.has("editor") && document.has("viewer"));
    }

    @Test
    void permissionsMapToRelationsAndBack() {
        assertEquals("viewer", FgaModel.relationFor(PermissionType.VIEWER));
        assertEquals("editor", FgaModel.relationFor(PermissionType.EDITOR));
        assertEquals("owner", FgaModel.relationFor(PermissionType.OWNER));
        assertEquals(Optional.of(PermissionType.EDITOR), FgaModel.permissionFor("editor"));
        assertEquals(Optional.empty(), FgaModel.permissionFor("member"));
    }
}
