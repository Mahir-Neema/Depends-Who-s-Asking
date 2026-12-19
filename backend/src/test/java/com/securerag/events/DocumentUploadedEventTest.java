package com.securerag.events;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DocumentUploadedEventTest {

    private final EventCodec codec = new EventCodec(new ObjectMapper());

    @Test
    void wireFormatMatchesTheSpec() throws Exception {
        String json = codec.toJson(DocumentUploadedEvent.of("doc_123", "tenant_1"));
        var tree = new ObjectMapper().readTree(json);
        assertEquals("DOCUMENT_UPLOADED", tree.get("event").asText());
        assertEquals("doc_123", tree.get("documentId").asText());
        assertEquals("tenant_1", tree.get("tenantId").asText());
        assertEquals(3, tree.size());
    }

    @Test
    void roundTrips() {
        DocumentUploadedEvent event = DocumentUploadedEvent.of("doc_123", "tenant_1");
        assertEquals(event, codec.fromJson(codec.toJson(event)));
    }

    @Test
    void rejectsOtherEventTypes() {
        assertThrows(IllegalArgumentException.class, () -> codec.fromJson(
                "{\"event\":\"SOMETHING_ELSE\",\"documentId\":\"x\",\"tenantId\":\"t\"}"));
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> codec.fromJson("not json"));
    }
}
