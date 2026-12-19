package com.securerag.events;

import java.util.ArrayList;
import java.util.List;

public class RecordingEventPublisher implements EventPublisher {

    public final List<DocumentUploadedEvent> events = new ArrayList<>();

    @Override
    public void publishDocumentUploaded(DocumentUploadedEvent event) {
        events.add(event);
    }
}
