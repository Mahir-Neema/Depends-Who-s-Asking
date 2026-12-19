package com.securerag.events;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaOperations;

public class KafkaEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    @SuppressWarnings("rawtypes")
    private final KafkaOperations kafka;
    private final EventCodec codec;
    private final String topic;

    public KafkaEventPublisher(@SuppressWarnings("rawtypes") KafkaOperations kafka, EventCodec codec, String topic) {
        this.kafka = kafka;
        this.codec = codec;
        this.topic = topic;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void publishDocumentUploaded(DocumentUploadedEvent event) {
        try {
            kafka.send(topic, event.documentId(), codec.toJson(event)).get(10, TimeUnit.SECONDS);
            log.info("published event={} document={}", event.event(), event.documentId());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EventPublishException(event.documentId(), e);
        } catch (ExecutionException | TimeoutException e) {
            throw new EventPublishException(event.documentId(), e);
        }
    }
}
