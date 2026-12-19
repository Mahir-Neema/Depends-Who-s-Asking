package com.securerag.ingest;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.events.DocumentUploadedEvent;
import com.securerag.events.EventPublisher;
import com.securerag.events.KafkaEventPublisher;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@TestPropertySource(properties = "securerag.kafka.enabled=true")
class KafkaIngestionIntegrationTest extends IntegrationTest {

    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    static {
        KAFKA.start();
    }

    @DynamicPropertySource
    static void kafkaProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired EventPublisher publisher;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Value("${securerag.kafka.topic}") String topic;

    @TempDir Path tempDir;

    @BeforeEach
    void seed() throws IOException {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        Path stored = tempDir.resolve("doc_1");
        Files.writeString(stored, "Q3 revenue was $42M.");
        documents.save(new Document("doc_1", "q3.txt", "admin", "tenant_1", stored.toString(), "PENDING"));
    }

    @Test
    void publishedEventIsConsumedAndDocumentBecomesReady() {
        assertInstanceOf(KafkaEventPublisher.class, publisher);

        publisher.publishDocumentUploaded(DocumentUploadedEvent.of("doc_1", "tenant_1"));

        await().atMost(Duration.ofSeconds(60)).untilAsserted(() ->
                assertEquals("READY", documents.findById("doc_1").orElseThrow().status()));
    }

    @Test
    void unknownDocumentEventGoesToDeadLetterTopic() {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (KafkaConsumer<String, String> consumer =
                     new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic + ".DLT"));

            publisher.publishDocumentUploaded(DocumentUploadedEvent.of("doc_missing", "tenant_1"));

            ConsumerRecord<String, String> dead =
                    KafkaTestUtils.getSingleRecord(consumer, topic + ".DLT", Duration.ofSeconds(60));
            assertEquals("doc_missing", dead.key());
        }
    }
}
