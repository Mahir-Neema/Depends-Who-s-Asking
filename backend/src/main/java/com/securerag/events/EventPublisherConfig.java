package com.securerag.events;

import com.securerag.ingest.IngestionHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;

@Configuration
public class EventPublisherConfig {

    @Bean
    @ConditionalOnProperty(name = "securerag.kafka.enabled", havingValue = "true")
    public EventPublisher kafkaEventPublisher(KafkaOperations<?, ?> template, EventCodec codec,
                                              @Value("${securerag.kafka.topic}") String topic) {
        return new KafkaEventPublisher(template, codec, topic);
    }

    @Bean
    @ConditionalOnProperty(name = "securerag.kafka.enabled", havingValue = "false", matchIfMissing = true)
    public EventPublisher inlineEventPublisher(IngestionHandler handler) {
        return new InlineEventPublisher(handler);
    }
}
