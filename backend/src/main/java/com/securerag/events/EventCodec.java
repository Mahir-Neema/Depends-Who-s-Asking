package com.securerag.events;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class EventCodec {

    private final ObjectMapper mapper;

    public EventCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String toJson(DocumentUploadedEvent event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (JacksonException e) {
            throw new IllegalStateException("Cannot serialize event", e);
        }
    }

    public DocumentUploadedEvent fromJson(String json) {
        DocumentUploadedEvent event;
        try {
            event = mapper.readValue(json, DocumentUploadedEvent.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Malformed event payload", e);
        }
        if (!DocumentUploadedEvent.TYPE.equals(event.event())) {
            throw new IllegalArgumentException("Unexpected event type: " + event.event());
        }
        return event;
    }
}
