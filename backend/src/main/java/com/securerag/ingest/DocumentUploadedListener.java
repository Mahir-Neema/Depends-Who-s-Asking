package com.securerag.ingest;

import com.securerag.events.DocumentUploadedEvent;
import com.securerag.events.EventCodec;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "securerag.kafka.enabled", havingValue = "true")
public class DocumentUploadedListener {

    private final EventCodec codec;
    private final IngestionHandler handler;

    public DocumentUploadedListener(EventCodec codec, IngestionHandler handler) {
        this.codec = codec;
        this.handler = handler;
    }

    @KafkaListener(topics = "${securerag.kafka.topic}",
                   groupId = "${spring.kafka.consumer.group-id}",
                   autoStartup = "${securerag.kafka.consumer-enabled:true}")
    public void onMessage(String payload) {
        DocumentUploadedEvent event = codec.fromJson(payload);
        handler.handle(event);
    }
}
