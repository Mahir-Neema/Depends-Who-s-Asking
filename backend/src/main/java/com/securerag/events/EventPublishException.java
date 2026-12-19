package com.securerag.events;

public class EventPublishException extends RuntimeException {
    public EventPublishException(String documentId, Throwable cause) {
        super("Could not publish upload event for document " + documentId, cause);
    }
}
