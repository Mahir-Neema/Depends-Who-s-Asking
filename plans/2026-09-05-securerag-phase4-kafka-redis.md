# SecureRAG Phase 4 — Kafka Ingestion + Redis Caching Implementation Plan (Spring Boot)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move document ingestion off the upload request onto a Kafka-backed worker, and add Redis caching for permissions, query results, and embeddings — without weakening any authorization guarantee from the MVP.

**Architecture:** Upload stores the file + a `PENDING` row, then publishes a `DOCUMENT_UPLOADED` event through an `EventPublisher` (Kafka, or inline when Kafka is off). A `@KafkaListener` hands events to `IngestionHandler`, which calls the existing `IngestionService.ingest(...)` seam; Spring Kafka's `DefaultErrorHandler` retries then dead-letters. Caching is layered as decorators (`CachingAuthorizationService`, `CachingQueryService`, `CachingEmbeddingClient`) selected by `@Primary` beans when `securerag.redis.enabled=true`; PostgreSQL stays the source of truth, keys are per-user, permission changes invalidate explicitly, and a global version counter enables "invalidate everything".

**Tech Stack:** Spring Kafka, Apache Kafka 3.8 (KRaft, Docker), spring-boot-starter-data-redis (Lettuce), Redis 7, Testcontainers (kafka, generic Redis), Awaitility, plus the MVP stack.

**Spec:** `docs/superpowers/specs/2026-09-05-securerag-phase4-kafka-redis.md`

**Prerequisite:** `docs/superpowers/plans/2026-09-02-securerag-mvp.md` executed: `backend/` has `SecureRagApplication`, `DocumentService`, `IngestionService`, `QueryService`, `AuthorizationService` + `RelationalAuthorizationService`, `PermissionService`, `AiClientConfig`, `IntegrationTest` base, `RecordingAiTestConfig`/`RecordingLlmClient` (test package `com.securerag.security`), and the `DemoSeeder`.

## Scope

- **Part A — Kafka (Tasks 1–4)** and **Part B — Redis (Tasks 5–8)** are independent; run either or both, in either order. Task 4 and Task 8 both touch `DocumentService` — the second one to run merges its lines with the first's.
- Out of scope: exactly-once, Redis Cluster, session cache, ReBAC (Phase 5 plan).

## Global Constraints

- **Unauthorized content must never be included in the LLM prompt** (PRD §15). Nothing here changes the retrieval pre-filter/post-filter.
- **Redis is never the source of truth for authorization** (§22): every cached authorization answer has a TTL and is explicitly invalidated on permission change (§26.7).
- **Cached responses respect user boundaries** (§26.6): every permission/query cache key contains the requesting `userId`.
- Kafka event wire format is exactly §21: `{"event":"DOCUMENT_UPLOADED","documentId":"…","tenantId":"…"}`.
- Delivery is at-least-once; the handler is idempotent (a `READY` document is skipped). 3 attempts (1 s backoff), then the `.DLT` topic; the document ends `FAILED`.
- Redis unreachable ⇒ caches fail open **to the database**, never to a stale or default-allow answer.
- Defaults `securerag.kafka.enabled=false`, `securerag.redis.enabled=false` ⇒ MVP behavior unchanged; the entire MVP test suite must stay green.
- Java 21, Spring Boot 3.3+; run tests with `cd ~/securerag/backend && ./mvnw test` (Docker required).
- Every git commit message ends with:

  ```
  Co-Authored-By: Claude Fable 5.1 <noreply@anthropic.com>
  Claude-Session: https://claude.ai/code/session_01UTamaHwY92HjhdXkjsWAZ3
  ```

## File Structure

```
securerag/
├── docker-compose.yml                                   (+ kafka, + redis)
├── backend/
│   ├── pom.xml                                          (+ spring-kafka, data-redis; test: testcontainers kafka, spring-kafka-test, awaitility)
│   └── src/main/java/com/securerag/
│       ├── events/DocumentUploadedEvent.java            record + factory                          (T1)
│       ├── events/EventCodec.java                       JSON encode/decode with type check       (T1)
│       ├── events/EventPublisher.java                   interface                                (T2)
│       ├── events/InlineEventPublisher.java             sync fallback                            (T2)
│       ├── events/KafkaEventPublisher.java              KafkaTemplate send + ack wait            (T3)
│       ├── events/EventPublisherConfig.java             selects Kafka vs inline                  (T4)
│       ├── ingest/IngestionHandler.java                 idempotent event handler                 (T2)
│       ├── ingest/DocumentUploadedListener.java         @KafkaListener                           (T3)
│       ├── config/KafkaConfig.java                      topics + retry/DLT error handler         (T3)
│       ├── document/DocumentService.java                publishes instead of ingesting           (T4)
│       ├── document/DocumentController.java             + GET /api/documents/{id}, 422 mapping   (T4)
│       ├── cache/CacheProperties.java                   TTLs                                     (T5)
│       ├── cache/VersionedKeys.java                     versioned key builder + bump             (T5)
│       ├── cache/CachingAuthorizationService.java       decorator                                (T5)
│       ├── cache/CacheConfig.java                       @Primary caching beans                   (T5, T7)
│       ├── cache/CachingEmbeddingClient.java            decorator                                (T6)
│       ├── cache/CachingQueryService.java               subclass decorator                       (T7)
│       ├── authz/AuthorizationService.java              + invalidate / invalidateAll defaults    (T5)
│       ├── authz/RelationalAuthorizationService.java    bean name "baseAuthorizationService"     (T5)
│       ├── authz/PermissionService.java                 + invalidation hooks                     (T8)
│       └── query/{QueryDebug,QueryService}.java         + cached flag, no-op invalidations       (T7)
│   └── src/test/java/com/securerag/
│       ├── events/{DocumentUploadedEventTest,AsyncUploadApiTest,RecordingEventPublisher,RecordingPublisherTestConfig}.java
│       ├── ingest/{IngestionHandlerTest,KafkaIngestionIntegrationTest}.java
│       ├── cache/{RedisTestSupport,CachingAuthorizationServiceTest,CachingEmbeddingClientTest,CachingQueryServiceTest,CacheSecurityTest}.java
└── frontend/
    ├── lib/api.ts                                       (+ document(id), QueryDebug.cached)
    └── components/{UploadForm.tsx (polling), DebugPanel.tsx (cached)}
```

---

## Part A — Kafka ingestion

### Task 1: Kafka in Docker Compose, dependencies, properties, and the upload event

**Files:**
- Modify: `docker-compose.yml`, `backend/pom.xml`, `backend/src/main/resources/application.yml`
- Create: `backend/src/main/java/com/securerag/events/DocumentUploadedEvent.java`, `events/EventCodec.java`
- Test: `backend/src/test/java/com/securerag/events/DocumentUploadedEventTest.java`

**Interfaces:**
- Produces: `record DocumentUploadedEvent(String event, String documentId, String tenantId)` with `static DocumentUploadedEvent of(documentId, tenantId)` and constant `TYPE = "DOCUMENT_UPLOADED"`; `EventCodec` (`@Component`) with `String toJson(DocumentUploadedEvent)` and `DocumentUploadedEvent fromJson(String)` (throws `IllegalArgumentException` for wrong type / bad JSON). Properties `securerag.kafka.enabled|consumer-enabled|topic`, `spring.kafka.*`.

- [ ] **Step 1: Add the Kafka service to `docker-compose.yml`**

Add under `services:` (single-node KRaft, no ZooKeeper):

```yaml
  kafka:
    image: apache/kafka:3.8.0
    ports:
      - "9092:9092"
    environment:
      KAFKA_NODE_ID: 1
      KAFKA_PROCESS_ROLES: broker,controller
      KAFKA_LISTENERS: PLAINTEXT://0.0.0.0:9092,CONTROLLER://0.0.0.0:9093
      KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092
      KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT
      KAFKA_CONTROLLER_QUORUM_VOTERS: 1@localhost:9093
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 1
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 1
      KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS: 0
      KAFKA_NUM_PARTITIONS: 3
```

- [ ] **Step 2: Add dependencies and properties**

`backend/pom.xml` — add to `<dependencies>`:

```xml
<dependency>
    <groupId>org.springframework.kafka</groupId>
    <artifactId>spring-kafka</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.kafka</groupId>
    <artifactId>spring-kafka-test</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>kafka</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.awaitility</groupId>
    <artifactId>awaitility</artifactId>
    <scope>test</scope>
</dependency>
```

`backend/src/main/resources/application.yml` — add (merge into the existing `spring:` and `securerag:` blocks):

```yaml
spring:
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    consumer:
      group-id: securerag-ingestion
      auto-offset-reset: earliest
      enable-auto-commit: false
    listener:
      ack-mode: record

securerag:
  kafka:
    enabled: ${KAFKA_ENABLED:false}
    consumer-enabled: ${KAFKA_CONSUMER_ENABLED:true}
    topic: document-uploaded
```

- [ ] **Step 3: Write the failing event test**

`backend/src/test/java/com/securerag/events/DocumentUploadedEventTest.java`:

```java
package com.securerag.events;

import com.fasterxml.jackson.databind.ObjectMapper;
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
```

- [ ] **Step 4: Run it to verify it fails**

Run: `cd ~/securerag/backend && ./mvnw test -Dtest=DocumentUploadedEventTest` — Expected: COMPILE FAILURE.

- [ ] **Step 5: Implement the event and codec**

`backend/src/main/java/com/securerag/events/DocumentUploadedEvent.java`:

```java
package com.securerag.events;

/** PRD §21 event. Only ids travel; the worker reads bytes from storage_path. */
public record DocumentUploadedEvent(String event, String documentId, String tenantId) {

    public static final String TYPE = "DOCUMENT_UPLOADED";

    public static DocumentUploadedEvent of(String documentId, String tenantId) {
        return new DocumentUploadedEvent(TYPE, documentId, tenantId);
    }
}
```

`backend/src/main/java/com/securerag/events/EventCodec.java`:

```java
package com.securerag.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize event", e);
        }
    }

    public DocumentUploadedEvent fromJson(String json) {
        DocumentUploadedEvent event;
        try {
            event = mapper.readValue(json, DocumentUploadedEvent.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Malformed event payload", e);
        }
        if (!DocumentUploadedEvent.TYPE.equals(event.event())) {
            throw new IllegalArgumentException("Unexpected event type: " + event.event());
        }
        return event;
    }
}
```

- [ ] **Step 6: Run the test to verify it passes**

Run: `./mvnw test -Dtest=DocumentUploadedEventTest` — Expected: PASS (4 tests).

- [ ] **Step 7: Commit**

```bash
cd ~/securerag
git add docker-compose.yml backend/
git commit -m "feat: add Kafka service, properties, and DOCUMENT_UPLOADED event codec"
```

---

### Task 2: Ingestion handler and the inline (no-Kafka) publisher

**Files:**
- Create: `backend/src/main/java/com/securerag/ingest/IngestionHandler.java`, `events/EventPublisher.java`, `events/InlineEventPublisher.java`
- Test: `backend/src/test/java/com/securerag/ingest/IngestionHandlerTest.java`

**Interfaces:**
- Consumes: `DocumentRepository`, `IngestionService` (MVP), `DocumentUploadedEvent` (Task 1).
- Produces: `IngestionHandler` (`@Service`) with `void handle(DocumentUploadedEvent)` — unknown document → `IllegalArgumentException` (not retryable); `READY` → no-op; reads `storagePath` bytes; calls `ingestion.ingest(id, name, bytes)`. `interface EventPublisher { void publishDocumentUploaded(DocumentUploadedEvent event); }`. `InlineEventPublisher(IngestionHandler)` calls the handler synchronously.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/securerag/ingest/IngestionHandlerTest.java`:

```java
package com.securerag.ingest;

import com.securerag.IntegrationTest;
import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.events.DocumentUploadedEvent;
import com.securerag.events.InlineEventPublisher;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IngestionHandlerTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired IngestionHandler handler;

    @TempDir Path tempDir;

    @BeforeEach
    void seed() throws IOException {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        Path stored = tempDir.resolve("doc_1");
        Files.writeString(stored, "Q3 revenue was $42M.");
        documents.save(new Document("doc_1", "q3.txt", "admin", "tenant_1", stored.toString(), "PENDING"));
    }

    @Test
    void readsStoredFileAndIngests() {
        handler.handle(DocumentUploadedEvent.of("doc_1", "tenant_1"));
        assertEquals("READY", documents.findById("doc_1").orElseThrow().status());
        Integer chunks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = 'doc_1'", Integer.class);
        assertEquals(1, chunks);
    }

    @Test
    void skipsDocumentsAlreadyReady() {
        documents.updateStatus("doc_1", "READY");
        handler.handle(DocumentUploadedEvent.of("doc_1", "tenant_1"));
        Integer chunks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = 'doc_1'", Integer.class);
        assertEquals(0, chunks, "a READY document must not be re-ingested on redelivery");
    }

    @Test
    void rejectsUnknownDocuments() {
        assertThrows(IllegalArgumentException.class,
                () -> handler.handle(DocumentUploadedEvent.of("doc_missing", "tenant_1")));
    }

    @Test
    void inlinePublisherIngestsImmediately() {
        new InlineEventPublisher(handler).publishDocumentUploaded(
                DocumentUploadedEvent.of("doc_1", "tenant_1"));
        assertEquals("READY", documents.findById("doc_1").orElseThrow().status());
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./mvnw test -Dtest=IngestionHandlerTest` — Expected: COMPILE FAILURE.

- [ ] **Step 3: Implement the handler and publisher**

`backend/src/main/java/com/securerag/ingest/IngestionHandler.java`:

```java
package com.securerag.ingest;

import com.securerag.document.Document;
import com.securerag.document.DocumentRepository;
import com.securerag.events.DocumentUploadedEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Shared by the inline publisher and the Kafka listener. Idempotent: delivery is
 * at-least-once, so a redelivered event for a READY document is a no-op.
 */
@Service
public class IngestionHandler {

    private static final Logger log = LoggerFactory.getLogger(IngestionHandler.class);

    private final DocumentRepository documents;
    private final IngestionService ingestion;

    public IngestionHandler(DocumentRepository documents, IngestionService ingestion) {
        this.documents = documents;
        this.ingestion = ingestion;
    }

    public void handle(DocumentUploadedEvent event) {
        Document doc = documents.findById(event.documentId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown document: " + event.documentId()));
        if ("READY".equals(doc.status())) {
            log.info("document={} already READY, skipping duplicate event", doc.id());
            return;
        }
        if (doc.storagePath() == null) {
            throw new IllegalArgumentException("Document " + doc.id() + " has no storage path");
        }
        byte[] data;
        try {
            data = Files.readAllBytes(Path.of(doc.storagePath()));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read stored file for " + doc.id(), e);
        }
        ingestion.ingest(doc.id(), doc.name(), data);
    }
}
```

`backend/src/main/java/com/securerag/events/EventPublisher.java`:

```java
package com.securerag.events;

public interface EventPublisher {

    void publishDocumentUploaded(DocumentUploadedEvent event);
}
```

`backend/src/main/java/com/securerag/events/InlineEventPublisher.java`:

```java
package com.securerag.events;

import com.securerag.ingest.IngestionHandler;

/** No-Kafka mode: ingest synchronously inside the upload request (MVP behavior). */
public class InlineEventPublisher implements EventPublisher {

    private final IngestionHandler handler;

    public InlineEventPublisher(IngestionHandler handler) {
        this.handler = handler;
    }

    @Override
    public void publishDocumentUploaded(DocumentUploadedEvent event) {
        handler.handle(event);
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./mvnw test -Dtest=IngestionHandlerTest` — Expected: PASS (4 tests).

- [ ] **Step 5: Commit**

```bash
cd ~/securerag
git add backend/
git commit -m "feat: add idempotent ingestion handler and inline event publisher"
```

---

### Task 3: Kafka publisher, listener, retry + dead-letter configuration

**Files:**
- Create: `backend/src/main/java/com/securerag/events/KafkaEventPublisher.java`, `events/EventPublishException.java`
- Create: `backend/src/main/java/com/securerag/ingest/DocumentUploadedListener.java`
- Create: `backend/src/main/java/com/securerag/config/KafkaConfig.java`
- Test: `backend/src/test/java/com/securerag/ingest/KafkaIngestionIntegrationTest.java`

**Interfaces:**
- Consumes: `EventCodec`, `DocumentUploadedEvent` (Task 1), `IngestionHandler`, `EventPublisher` (Task 2).
- Produces: `KafkaEventPublisher(KafkaTemplate<Object,Object>, EventCodec, String topic)` — sends key=documentId, value=JSON, waits ≤10 s for the ack, throws `EventPublishException` (RuntimeException) otherwise. `DocumentUploadedListener` — `@KafkaListener` active only when `securerag.kafka.enabled=true`, auto-start governed by `securerag.kafka.consumer-enabled`. `KafkaConfig` — creates `<topic>` and `<topic>.DLT` (3 partitions) and a `DefaultErrorHandler` (3 attempts, 1 s backoff, `IllegalArgumentException` not retried) with `DeadLetterPublishingRecoverer`.

- [ ] **Step 1: Write the failing integration test**

`backend/src/test/java/com/securerag/ingest/KafkaIngestionIntegrationTest.java`:

```java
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
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./mvnw test -Dtest=KafkaIngestionIntegrationTest` — Expected: COMPILE FAILURE (`KafkaEventPublisher` missing).

- [ ] **Step 3: Implement the publisher, listener, and Kafka config**

`backend/src/main/java/com/securerag/events/EventPublishException.java`:

```java
package com.securerag.events;

public class EventPublishException extends RuntimeException {
    public EventPublishException(String documentId, Throwable cause) {
        super("Could not publish upload event for document " + documentId, cause);
    }
}
```

`backend/src/main/java/com/securerag/events/KafkaEventPublisher.java`:

```java
package com.securerag.events;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

public class KafkaEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final KafkaTemplate<Object, Object> kafka;
    private final EventCodec codec;
    private final String topic;

    public KafkaEventPublisher(KafkaTemplate<Object, Object> kafka, EventCodec codec, String topic) {
        this.kafka = kafka;
        this.codec = codec;
        this.topic = topic;
    }

    @Override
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
```

`backend/src/main/java/com/securerag/ingest/DocumentUploadedListener.java`:

```java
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
        DocumentUploadedEvent event = codec.fromJson(payload); // IllegalArgumentException → DLT, no retry
        handler.handle(event);
    }
}
```

`backend/src/main/java/com/securerag/config/KafkaConfig.java`:

```java
package com.securerag.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@ConditionalOnProperty(name = "securerag.kafka.enabled", havingValue = "true")
public class KafkaConfig {

    @Bean
    public NewTopic documentUploadedTopic(@Value("${securerag.kafka.topic}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic documentUploadedDeadLetterTopic(@Value("${securerag.kafka.topic}") String topic) {
        return TopicBuilder.name(topic + ".DLT").partitions(3).replicas(1).build();
    }

    /** 3 attempts 1 s apart, then the record is republished to <topic>.DLT. */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> template) {
        DefaultErrorHandler handler = new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(template), new FixedBackOff(1000L, 2L));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./mvnw test -Dtest=KafkaIngestionIntegrationTest` — Expected: PASS (2 tests; first run pulls the Kafka image).

(Also confirm the MVP suite is untouched: `./mvnw test` — all green; without the property no Kafka beans are created.)

- [ ] **Step 5: Commit**

```bash
cd ~/securerag
git add backend/
git commit -m "feat: add Kafka event publisher, ingestion listener, and retry/dead-letter handling"
```

---

### Task 4: Wire async upload — publisher selection, document status endpoint, UI polling

**Files:**
- Create: `backend/src/main/java/com/securerag/events/EventPublisherConfig.java`
- Modify: `backend/src/main/java/com/securerag/document/DocumentService.java` (publish instead of ingest)
- Modify: `backend/src/main/java/com/securerag/document/DocumentController.java` (+ `GET /api/documents/{id}`, 422/503 mapping)
- Test: `backend/src/test/java/com/securerag/events/RecordingEventPublisher.java`, `events/RecordingPublisherTestConfig.java`, `events/AsyncUploadApiTest.java`
- Modify: `frontend/lib/api.ts`, `frontend/components/UploadForm.tsx`, `README.md`

**Interfaces:**
- Consumes: Tasks 1–3.
- Produces: `EventPublisherConfig` — Kafka publisher when `securerag.kafka.enabled=true`, inline otherwise. `DocumentService(DocumentRepository, EventPublisher, uploadDir)` — `upload` returns the document as stored (`PENDING` under Kafka, `READY` inline). `GET /api/documents/{documentId}` → `DocumentResponse`; admins any, others only readable documents, else 404. `IngestionException` → 422, `EventPublishException` → 503. Frontend `api.document(id)` and a polling upload form.

- [ ] **Step 1: Write the failing API test**

`backend/src/test/java/com/securerag/events/RecordingEventPublisher.java`:

```java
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
```

`backend/src/test/java/com/securerag/events/RecordingPublisherTestConfig.java`:

```java
package com.securerag.events;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class RecordingPublisherTestConfig {

    @Bean
    @Primary
    public RecordingEventPublisher recordingEventPublisher() {
        return new RecordingEventPublisher();
    }
}
```

`backend/src/test/java/com/securerag/events/AsyncUploadApiTest.java`:

```java
package com.securerag.events;

import com.securerag.IntegrationTest;
import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionType;
import com.securerag.ingest.IngestionHandler;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(RecordingPublisherTestConfig.class)
class AsyncUploadApiTest extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PermissionRepository permissions;
    @Autowired RecordingEventPublisher publisher;
    @Autowired IngestionHandler handler;

    @BeforeEach
    void seed() {
        publisher.events.clear();
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
    }

    private String upload(String filename, String content) throws Exception {
        MvcResult result = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", filename, "text/plain", content.getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    @Test
    void uploadReturnsPendingAndPublishesOneEvent() throws Exception {
        String docId = upload("q3.txt", "Q3 revenue was $42M.");
        assertEquals(1, publisher.events.size());
        assertEquals(docId, publisher.events.get(0).documentId());
        assertEquals("tenant_1", publisher.events.get(0).tenantId());

        mvc.perform(get("/api/documents/" + docId).header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void documentStatusIsOnlyVisibleToAdminsAndReaders() throws Exception {
        String docId = upload("q3.txt", "Q3 revenue was $42M.");

        mvc.perform(get("/api/documents/" + docId).header("X-User-Id", "alice"))
                .andExpect(status().isNotFound());

        permissions.upsert("alice", docId, PermissionType.VIEWER);
        mvc.perform(get("/api/documents/" + docId).header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(docId));

        mvc.perform(get("/api/documents/doc_nope").header("X-User-Id", "admin"))
                .andExpect(status().isNotFound());
    }

    @Test
    void readyDocumentsStayQueryableWhileOthersArePending() throws Exception {
        String readyId = upload("q3.txt", "Q3 revenue was $42M.");
        handler.handle(publisher.events.get(0)); // simulate the worker finishing this one
        permissions.upsert("alice", readyId, PermissionType.VIEWER);
        upload("roadmap.txt", "Roadmap for Q4."); // stays PENDING

        mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q3 revenue was $42M.\"}")
                        .header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[0].documentId").value(readyId));
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./mvnw test -Dtest=AsyncUploadApiTest` — Expected: FAIL (`GET /api/documents/{id}` is 404 for admin; events list empty because `DocumentService` still ingests inline).

- [ ] **Step 3: Implement the publisher config, service change, and endpoint**

`backend/src/main/java/com/securerag/events/EventPublisherConfig.java`:

```java
package com.securerag.events;

import com.securerag.ingest.IngestionHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

@Configuration
public class EventPublisherConfig {

    @Bean
    @ConditionalOnProperty(name = "securerag.kafka.enabled", havingValue = "true")
    public EventPublisher kafkaEventPublisher(KafkaTemplate<Object, Object> template, EventCodec codec,
                                              @Value("${securerag.kafka.topic}") String topic) {
        return new KafkaEventPublisher(template, codec, topic);
    }

    @Bean
    @ConditionalOnProperty(name = "securerag.kafka.enabled", havingValue = "false", matchIfMissing = true)
    public EventPublisher inlineEventPublisher(IngestionHandler handler) {
        return new InlineEventPublisher(handler);
    }
}
```

Replace `backend/src/main/java/com/securerag/document/DocumentService.java`:

```java
package com.securerag.document;

import com.securerag.events.DocumentUploadedEvent;
import com.securerag.events.EventPublisher;
import com.securerag.user.User;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {

    private final DocumentRepository documents;
    private final EventPublisher publisher;
    private final Path uploadDir;

    public DocumentService(DocumentRepository documents, EventPublisher publisher,
                           @Value("${securerag.upload-dir:./data/uploads}") String uploadDir) {
        this.documents = documents;
        this.publisher = publisher;
        this.uploadDir = Path.of(uploadDir);
    }

    public Document upload(User owner, String filename, byte[] bytes) {
        String id = "doc_" + UUID.randomUUID();
        try {
            Files.createDirectories(uploadDir);
            Path stored = uploadDir.resolve(id);
            Files.write(stored, bytes);
            documents.save(new Document(id, filename, owner.id(), owner.tenantId(),
                    stored.toString(), "PENDING"));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store upload " + filename, e);
        }
        // Inline publisher ingests right here; Kafka publisher hands off to the worker.
        publisher.publishDocumentUploaded(DocumentUploadedEvent.of(id, owner.tenantId()));
        return documents.findById(id).orElseThrow();
    }
}
```

In `backend/src/main/java/com/securerag/document/DocumentController.java` add the imports `com.securerag.authz.PermissionType`, `com.securerag.events.EventPublishException`, `com.securerag.ingest.IngestionException`, `org.springframework.http.HttpStatus`, `org.springframework.http.ResponseEntity`, `org.springframework.web.bind.annotation.ExceptionHandler`, `org.springframework.web.bind.annotation.PathVariable`, `org.springframework.web.server.ResponseStatusException`, and these methods:

```java
    @GetMapping("/api/documents/{documentId}")
    public DocumentResponse get(@RequestHeader(value = "X-User-Id", required = false) String userId,
                                @PathVariable String documentId) {
        User user = currentUser.require(userId);
        Document doc = documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown document"));
        boolean allowed = "ADMIN".equals(user.role())
                || authz.checkPermission(user.id(), documentId, PermissionType.VIEWER);
        if (!allowed) {
            // Same 404 as "does not exist": never confirm a restricted document's existence.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown document");
        }
        return DocumentResponse.from(doc);
    }

    @ExceptionHandler(IngestionException.class)
    public ResponseEntity<String> ingestionFailed(IngestionException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(e.getMessage());
    }

    @ExceptionHandler(EventPublishException.class)
    public ResponseEntity<String> publishFailed(EventPublishException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(e.getMessage());
    }
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./mvnw test` — Expected: `AsyncUploadApiTest` PASS (3 tests) and the whole suite green (MVP tests still see synchronous `READY` uploads via the inline publisher; `DemoSeeder` is unchanged — under Kafka its documents become `READY` a few seconds after startup).

- [ ] **Step 5: Frontend — status endpoint + polling upload form**

Add to the `api` object in `frontend/lib/api.ts`:

```ts
  document: (id: string) => request<Doc>(`/api/documents/${id}`),
```

Replace the `upload` function body in `frontend/components/UploadForm.tsx`:

```tsx
  async function upload(e: React.FormEvent) {
    e.preventDefault();
    const file = input.current?.files?.[0];
    if (!file) return;
    setStatus("Uploading…");
    try {
      const doc = await api.upload(file);
      let current = doc.status;
      const deadline = Date.now() + 60_000;
      while (current === "PENDING" && Date.now() < deadline) {
        setStatus("Processing…");
        await new Promise((r) => setTimeout(r, 1000));
        current = (await api.document(doc.id)).status;
      }
      setStatus(
        current === "READY"
          ? "Uploaded and ingested."
          : current === "PENDING"
            ? "Still processing — refresh the page later."
            : "Ingestion failed — check the file format.",
      );
      if (input.current) input.current.value = "";
      onUploaded();
    } catch (err) {
      setStatus(String(err));
    }
  }
```

Run: `cd ~/securerag/frontend && npm test && npm run build` — Expected: green.

- [ ] **Step 6: README — Kafka section**

Append to `README.md`:

```markdown
## Asynchronous ingestion (Kafka)

```bash
docker compose up -d                       # now also starts kafka on localhost:9092
cd backend && KAFKA_ENABLED=true SPRING_PROFILES_ACTIVE=seed ./mvnw spring-boot:run
```

Uploads return `status: "PENDING"`; the in-process listener ingests them and the admin
UI polls `GET /api/documents/{id}` until `READY`. Failed events retry 3× then land on
`document-uploaded.DLT` and the document shows `FAILED`.

Separate workers: run the API with `KAFKA_ENABLED=true KAFKA_CONSUMER_ENABLED=false`
and each worker with `KAFKA_ENABLED=true SERVER_PORT=0`. Workers need access to
`securerag.upload-dir` (shared volume) because only ids travel on the event.
```

- [ ] **Step 7: Commit**

```bash
cd ~/securerag
git add backend/ frontend/ README.md
git commit -m "feat: publish upload events, add document status endpoint, and poll ingestion in the UI"
```

---

## Part B — Redis caching

### Task 5: Redis in Docker Compose, cache primitives, and the permission cache

**Files:**
- Modify: `docker-compose.yml`, `backend/pom.xml`, `backend/src/main/resources/application.yml`
- Create: `backend/src/main/java/com/securerag/cache/CacheProperties.java`, `cache/VersionedKeys.java`, `cache/CachingAuthorizationService.java`, `cache/CacheConfig.java`
- Modify: `backend/src/main/java/com/securerag/authz/AuthorizationService.java` (default `invalidate`/`invalidateAll`), `authz/RelationalAuthorizationService.java` (bean name)
- Test: `backend/src/test/java/com/securerag/cache/RedisTestSupport.java`, `cache/CachingAuthorizationServiceTest.java`

**Interfaces:**
- Produces: `record CacheProperties(int authzTtlSeconds, int queryTtlSeconds, int embeddingTtlSeconds)` bound to `securerag.cache`; `VersionedKeys(StringRedisTemplate)` with `String key(String... parts)` → `securerag:v{n}:part:part…`, `void bump()`; `AuthorizationService` gains `default void invalidate(String userId, String documentId) {}` and `default void invalidateAll() {}`; `RelationalAuthorizationService` is bean `baseAuthorizationService`; `CachingAuthorizationService(inner, redis, Duration ttl)` decorator (fails open to `inner` when Redis errors); `CacheConfig` (active when `securerag.redis.enabled=true`) declares the `@Primary` caching `AuthorizationService`. Test support: `RedisTestSupport.REDIS` container, `RedisTestSupport.template()`, `RedisTestSupport.flush(template)`.

- [ ] **Step 1: Compose, dependency, properties**

Add to `docker-compose.yml` `services:`:

```yaml
  redis:
    image: redis:7-alpine
    ports:
      - "6379:6379"
```

`backend/pom.xml`:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

`application.yml` (merge):

```yaml
spring:
  data:
    redis:
      host: ${REDIS_HOST:localhost}
      port: ${REDIS_PORT:6379}

securerag:
  redis:
    enabled: ${REDIS_ENABLED:false}
  cache:
    authz-ttl-seconds: 300
    query-ttl-seconds: 60
    embedding-ttl-seconds: 86400
```

- [ ] **Step 2: Interface defaults and bean name**

In `backend/src/main/java/com/securerag/authz/AuthorizationService.java` add inside the interface:

```java
    /** Called after a permission change for this user/document. No-op unless a cache wraps this service. */
    default void invalidate(String userId, String documentId) {
    }

    /** Called after a change with broad or unknown blast radius (Phase 5 group membership). */
    default void invalidateAll() {
    }
```

In `RelationalAuthorizationService.java` change `@Service` to `@Service("baseAuthorizationService")`.

- [ ] **Step 3: Write the test support class and the failing test**

`backend/src/test/java/com/securerag/cache/RedisTestSupport.java`:

```java
package com.securerag.cache;

import java.time.Duration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

public final class RedisTestSupport {

    public static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    static {
        REDIS.start();
    }

    private RedisTestSupport() {
    }

    public static StringRedisTemplate template() {
        return template(REDIS.getHost(), REDIS.getMappedPort(6379));
    }

    /** A template pointing at an arbitrary host/port — used to simulate Redis being down. */
    public static StringRedisTemplate template(String host, int port) {
        LettuceClientConfiguration client = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(500)).build();
        LettuceConnectionFactory factory =
                new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port), client);
        factory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        return template;
    }

    public static void flush(StringRedisTemplate template) {
        template.getConnectionFactory().getConnection().serverCommands().flushAll();
    }
}
```

`backend/src/test/java/com/securerag/cache/CachingAuthorizationServiceTest.java`:

```java
package com.securerag.cache;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CachingAuthorizationServiceTest {

    static class CountingAuthorizationService implements AuthorizationService {
        final Set<String> readable = new HashSet<>();
        int checks;
        int lists;

        @Override
        public boolean checkPermission(String userId, String documentId, PermissionType required) {
            checks++;
            return readable.contains(documentId);
        }

        @Override
        public Set<String> listAccessibleDocumentIds(String userId) {
            lists++;
            return new HashSet<>(readable);
        }
    }

    StringRedisTemplate redis = RedisTestSupport.template();
    CountingAuthorizationService inner = new CountingAuthorizationService();
    CachingAuthorizationService cache =
            new CachingAuthorizationService(inner, redis, Duration.ofSeconds(60));

    @BeforeEach
    void flush() {
        RedisTestSupport.flush(redis);
        inner.readable.add("doc_1");
    }

    @Test
    void cachesPermissionChecksWithTtl() {
        assertTrue(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertTrue(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertEquals(1, inner.checks);

        String key = new VersionedKeys(redis).key("authz", "check", "alice", "doc_1", "VIEWER");
        Long ttl = redis.getExpire(key);
        assertTrue(ttl != null && ttl > 0 && ttl <= 60, "expected a TTL, got " + ttl);
    }

    @Test
    void cachesAccessibleDocumentsIncludingEmptySets() {
        assertEquals(Set.of("doc_1"), cache.listAccessibleDocumentIds("alice"));
        assertEquals(Set.of("doc_1"), cache.listAccessibleDocumentIds("alice"));
        assertEquals(1, inner.lists);

        inner.readable.clear();
        assertEquals(Set.of(), cache.listAccessibleDocumentIds("bob"));
        assertEquals(Set.of(), cache.listAccessibleDocumentIds("bob"));
        assertEquals(2, inner.lists);
    }

    @Test
    void invalidateDropsBothCachesForThatUserAndDocument() {
        cache.checkPermission("alice", "doc_1", PermissionType.VIEWER);
        cache.listAccessibleDocumentIds("alice");
        inner.readable.clear(); // permission revoked in the source of truth

        assertTrue(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER),
                "before invalidation the cached answer is returned (TTL bounds staleness)");
        cache.invalidate("alice", "doc_1");

        assertFalse(cache.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertEquals(Set.of(), cache.listAccessibleDocumentIds("alice"));
    }

    @Test
    void invalidateAllBumpsTheVersionSoEveryKeyMisses() {
        cache.checkPermission("alice", "doc_1", PermissionType.VIEWER);
        cache.checkPermission("bob", "doc_1", PermissionType.VIEWER);
        assertEquals(2, inner.checks);

        cache.invalidateAll();

        cache.checkPermission("alice", "doc_1", PermissionType.VIEWER);
        cache.checkPermission("bob", "doc_1", PermissionType.VIEWER);
        assertEquals(4, inner.checks);
    }

    @Test
    void failsOpenToTheDatabaseWhenRedisIsDown() {
        StringRedisTemplate down = RedisTestSupport.template("localhost", 1);
        CachingAuthorizationService cacheWithDeadRedis =
                new CachingAuthorizationService(inner, down, Duration.ofSeconds(60));

        assertTrue(cacheWithDeadRedis.checkPermission("alice", "doc_1", PermissionType.VIEWER));
        assertEquals(Set.of("doc_1"), cacheWithDeadRedis.listAccessibleDocumentIds("alice"));
        assertEquals(1, inner.checks);
        assertEquals(1, inner.lists);
    }
}
```

- [ ] **Step 4: Run it to verify it fails**

Run: `./mvnw test -Dtest=CachingAuthorizationServiceTest` — Expected: COMPILE FAILURE.

- [ ] **Step 5: Implement the properties, keys, decorator, and config**

`backend/src/main/java/com/securerag/cache/CacheProperties.java`:

```java
package com.securerag.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "securerag.cache")
public record CacheProperties(@DefaultValue("300") int authzTtlSeconds,
                              @DefaultValue("60") int queryTtlSeconds,
                              @DefaultValue("86400") int embeddingTtlSeconds) {
}
```

`backend/src/main/java/com/securerag/cache/VersionedKeys.java`:

```java
package com.securerag.cache;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Every authorization/query cache key embeds a global version number, so
 * bumping it invalidates everything at once (old keys just expire).
 */
public class VersionedKeys {

    static final String NAMESPACE = "securerag";
    private static final String VERSION_KEY = NAMESPACE + ":version";

    private final StringRedisTemplate redis;

    public VersionedKeys(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String version() {
        String v = redis.opsForValue().get(VERSION_KEY);
        return v == null ? "0" : v;
    }

    public String key(String... parts) {
        return NAMESPACE + ":v" + version() + ":" + String.join(":", parts);
    }

    public void bump() {
        redis.opsForValue().increment(VERSION_KEY);
    }
}
```

`backend/src/main/java/com/securerag/cache/CachingAuthorizationService.java`:

```java
package com.securerag.cache;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Permission cache (PRD §22). Redis is never the source of truth: entries carry a
 * TTL, are deleted on permission change, and any Redis failure falls through to
 * the wrapped service.
 */
public class CachingAuthorizationService implements AuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(CachingAuthorizationService.class);

    private final AuthorizationService inner;
    private final StringRedisTemplate redis;
    private final VersionedKeys keys;
    private final Duration ttl;

    public CachingAuthorizationService(AuthorizationService inner, StringRedisTemplate redis, Duration ttl) {
        this.inner = inner;
        this.redis = redis;
        this.keys = new VersionedKeys(redis);
        this.ttl = ttl;
    }

    @Override
    public boolean checkPermission(String userId, String documentId, PermissionType required) {
        String[] parts = {"authz", "check", userId, documentId, required.name()};
        Optional<String> cached = tryGet(parts);
        if (cached.isPresent()) {
            return "1".equals(cached.get());
        }
        boolean allowed = inner.checkPermission(userId, documentId, required);
        trySet(allowed ? "1" : "0", parts);
        return allowed;
    }

    @Override
    public Set<String> listAccessibleDocumentIds(String userId) {
        String[] parts = {"authz", "docs", userId};
        Optional<String> cached = tryGet(parts);
        if (cached.isPresent()) {
            String value = cached.get();
            return value.isEmpty() ? new HashSet<>() : new HashSet<>(Arrays.asList(value.split(",")));
        }
        Set<String> ids = inner.listAccessibleDocumentIds(userId);
        trySet(String.join(",", ids), parts);
        return ids;
    }

    @Override
    public void invalidate(String userId, String documentId) {
        try {
            List<String> stale = new ArrayList<>();
            stale.add(keys.key("authz", "docs", userId));
            for (PermissionType p : PermissionType.values()) {
                stale.add(keys.key("authz", "check", userId, documentId, p.name()));
            }
            redis.delete(stale);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during invalidate ({}); entries expire by TTL", e.getMessage());
        }
        inner.invalidate(userId, documentId);
    }

    @Override
    public void invalidateAll() {
        try {
            keys.bump();
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during invalidateAll ({})", e.getMessage());
        }
        inner.invalidateAll();
    }

    private Optional<String> tryGet(String... parts) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(keys.key(parts)));
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, bypassing permission cache ({})", e.getMessage());
            return Optional.empty();
        }
    }

    private void trySet(String value, String... parts) {
        try {
            redis.opsForValue().set(keys.key(parts), value, ttl);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, not caching ({})", e.getMessage());
        }
    }
}
```

`backend/src/main/java/com/securerag/cache/CacheConfig.java`:

```java
package com.securerag.cache;

import com.securerag.authz.AuthorizationService;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
@ConditionalOnProperty(name = "securerag.redis.enabled", havingValue = "true")
public class CacheConfig {

    @Bean
    @Primary
    public AuthorizationService cachingAuthorizationService(
            @Qualifier("baseAuthorizationService") AuthorizationService inner,
            StringRedisTemplate redis, CacheProperties props) {
        return new CachingAuthorizationService(inner, redis, Duration.ofSeconds(props.authzTtlSeconds()));
    }
}
```

- [ ] **Step 6: Run the tests to verify they pass**

Run: `./mvnw test -Dtest=CachingAuthorizationServiceTest` — Expected: PASS (5 tests). Then `./mvnw test` — whole suite green (caching is off by default).

- [ ] **Step 7: Commit**

```bash
cd ~/securerag
git add docker-compose.yml backend/
git commit -m "feat: add Redis service, versioned cache keys, and permission cache decorator"
```

---

### Task 6: Embedding cache

**Files:**
- Create: `backend/src/main/java/com/securerag/cache/CachingEmbeddingClient.java`
- Modify: `backend/src/main/java/com/securerag/config/AiClientConfig.java` (wrap when Redis enabled)
- Test: `backend/src/test/java/com/securerag/cache/CachingEmbeddingClientTest.java`

**Interfaces:**
- Consumes: `EmbeddingClient` (MVP), `CacheProperties`, `RedisTestSupport` (Task 5).
- Produces: `CachingEmbeddingClient(EmbeddingClient inner, StringRedisTemplate redis, String model, Duration ttl)` — content-addressed keys `securerag:emb:{model}:{sha256(text)}` (not versioned: no authorization semantics), batch order preserved, fails open to `inner`.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/securerag/cache/CachingEmbeddingClientTest.java`:

```java
package com.securerag.cache;

import com.securerag.ai.EmbeddingClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CachingEmbeddingClientTest {

    static class RecordingEmbeddingClient implements EmbeddingClient {
        final List<List<String>> batches = new ArrayList<>();

        @Override
        public List<float[]> embed(List<String> texts) {
            batches.add(texts);
            return texts.stream().map(t -> new float[]{t.length(), 0.5f}).toList();
        }
    }

    StringRedisTemplate redis = RedisTestSupport.template();
    RecordingEmbeddingClient inner = new RecordingEmbeddingClient();
    CachingEmbeddingClient cache =
            new CachingEmbeddingClient(inner, redis, "text-embedding-3-small", Duration.ofHours(1));

    @BeforeEach
    void flush() {
        RedisTestSupport.flush(redis);
    }

    @Test
    void secondEmbeddingOfSameTextDoesNotCallInner() {
        float[] first = cache.embedOne("hello");
        float[] second = cache.embedOne("hello");
        assertArrayEquals(first, second, 0f);
        assertEquals(1, inner.batches.size());
    }

    @Test
    void mixedBatchOnlyEmbedsMissesAndPreservesOrder() {
        cache.embedOne("b");
        List<float[]> out = cache.embed(List.of("a", "b", "ccc"));
        assertEquals(2, inner.batches.size());
        assertEquals(List.of("a", "ccc"), inner.batches.get(1));
        assertEquals(1f, out.get(0)[0]);
        assertEquals(1f, out.get(1)[0]);
        assertEquals(3f, out.get(2)[0]);
    }

    @Test
    void failsOpenWhenRedisIsDown() {
        CachingEmbeddingClient dead = new CachingEmbeddingClient(
                inner, RedisTestSupport.template("localhost", 1), "m", Duration.ofHours(1));
        assertEquals(5f, dead.embedOne("hello")[0]);
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./mvnw test -Dtest=CachingEmbeddingClientTest` — Expected: COMPILE FAILURE.

- [ ] **Step 3: Implement the decorator and wire it**

`backend/src/main/java/com/securerag/cache/CachingEmbeddingClient.java`:

```java
package com.securerag.cache;

import com.securerag.ai.EmbeddingClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Content-addressed embedding cache; safe to share across users. */
public class CachingEmbeddingClient implements EmbeddingClient {

    private static final Logger log = LoggerFactory.getLogger(CachingEmbeddingClient.class);

    private final EmbeddingClient inner;
    private final StringRedisTemplate redis;
    private final String model;
    private final Duration ttl;

    public CachingEmbeddingClient(EmbeddingClient inner, StringRedisTemplate redis, String model, Duration ttl) {
        this.inner = inner;
        this.redis = redis;
        this.model = model;
        this.ttl = ttl;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<String> keys = texts.stream().map(t -> "securerag:emb:" + model + ":" + sha256(t)).toList();
        List<String> cached = tryMultiGet(keys);

        float[][] out = new float[texts.size()][];
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) {
            String hit = cached.get(i);
            if (hit != null) {
                out[i] = decode(hit);
            } else {
                missing.add(i);
            }
        }
        if (!missing.isEmpty()) {
            List<float[]> fresh = inner.embed(missing.stream().map(texts::get).toList());
            for (int j = 0; j < missing.size(); j++) {
                int i = missing.get(j);
                out[i] = fresh.get(j);
                trySet(keys.get(i), encode(fresh.get(j)));
            }
        }
        return Arrays.asList(out);
    }

    private List<String> tryMultiGet(List<String> keys) {
        try {
            List<String> values = redis.opsForValue().multiGet(keys);
            return values != null ? values : Collections.nCopies(keys.size(), null);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, bypassing embedding cache ({})", e.getMessage());
            return Collections.nCopies(keys.size(), null);
        }
    }

    private void trySet(String key, String value) {
        try {
            redis.opsForValue().set(key, value, ttl);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, not caching embedding ({})", e.getMessage());
        }
    }

    static String encode(float[] v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.toString();
    }

    static float[] decode(String s) {
        String[] parts = s.split(",");
        float[] v = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            v[i] = Float.parseFloat(parts[i]);
        }
        return v;
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

Replace the `embeddingClient` bean method in `backend/src/main/java/com/securerag/config/AiClientConfig.java` (add imports `com.securerag.cache.CacheProperties`, `com.securerag.cache.CachingEmbeddingClient`, `java.time.Duration`, `org.springframework.beans.factory.ObjectProvider`, `org.springframework.beans.factory.annotation.Value`, `org.springframework.data.redis.core.StringRedisTemplate`):

```java
    @Bean
    public EmbeddingClient embeddingClient(OpenAiProperties props,
                                           @Value("${securerag.redis.enabled:false}") boolean redisEnabled,
                                           ObjectProvider<StringRedisTemplate> redis,
                                           CacheProperties cache) {
        EmbeddingClient base;
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.warn("OPENAI_API_KEY not set — using FakeEmbeddingClient (deterministic, non-semantic)");
            base = new FakeEmbeddingClient();
        } else {
            base = new OpenAiEmbeddingClient(props, RestClient.builder());
        }
        StringRedisTemplate template = redis.getIfAvailable();
        if (redisEnabled && template != null) {
            return new CachingEmbeddingClient(base, template, props.embeddingModel(),
                    Duration.ofSeconds(cache.embeddingTtlSeconds()));
        }
        return base;
    }
```

The MVP's `AiClientConfigTest` calls `config.embeddingClient(props)`; update those two calls to `config.embeddingClient(props, false, new StaticObjectProvider(), new CacheProperties(300, 60, 86400))` — simplest: pass `null` for the provider is not allowed, so add this tiny helper inside `AiClientConfigTest`:

```java
    private static ObjectProvider<StringRedisTemplate> noRedis() {
        return new org.springframework.beans.factory.support.DefaultListableBeanFactory()
                .getBeanProvider(StringRedisTemplate.class);
    }
```

and call `config.embeddingClient(props, false, noRedis(), new CacheProperties(300, 60, 86400))`.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./mvnw test -Dtest='CachingEmbeddingClientTest,AiClientConfigTest'` — Expected: PASS.

- [ ] **Step 5: Commit**

```bash
cd ~/securerag
git add backend/
git commit -m "feat: add content-addressed embedding cache"
```

---

### Task 7: Query result cache

**Files:**
- Modify: `backend/src/main/java/com/securerag/query/QueryDebug.java` (+ `cached`), `query/QueryService.java` (+ no-op `invalidateUser`/`invalidateAll`, `cached=false`)
- Create: `backend/src/main/java/com/securerag/cache/CachingQueryService.java`
- Modify: `backend/src/main/java/com/securerag/cache/CacheConfig.java` (+ `@Primary QueryService`)
- Test: `backend/src/test/java/com/securerag/cache/CachingQueryServiceTest.java`

**Interfaces:**
- Consumes: `QueryService`, `QueryResult`, `PromptBuilder` (MVP), `VersionedKeys` (Task 5).
- Produces: `QueryDebug(requestId, candidateChunks, authorizedChunks, retrievalMillis, llmMillis, boolean cached)`; `QueryService.invalidateUser(String)` and `invalidateAll()` (no-ops); `CachingQueryService extends QueryService` — key `query:{userId}:{sha256(normalized question)}`, index set `querykeys:{userId}`, cached hits return `debug.cached=true`, `invalidateUser` deletes that user's entries, `invalidateAll` bumps the version.

- [ ] **Step 1: Extend the debug record and the base service**

`backend/src/main/java/com/securerag/query/QueryDebug.java`:

```java
package com.securerag.query;

public record QueryDebug(String requestId, int candidateChunks, int authorizedChunks,
                         long retrievalMillis, long llmMillis, boolean cached) {
}
```

In `QueryService.answer(...)` change both `new QueryDebug(...)` calls to pass `false` as the last argument, and add to the class:

```java
    /** Hooks for the query cache; no-ops in the base service. */
    public void invalidateUser(String userId) {
    }

    public void invalidateAll() {
    }
```

Run: `./mvnw test` — Expected: still green (no test constructs `QueryDebug` directly).

- [ ] **Step 2: Write the failing test**

`backend/src/test/java/com/securerag/cache/CachingQueryServiceTest.java`:

```java
package com.securerag.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.chunk.ChunkRepository;
import com.securerag.chunk.RetrievedChunk;
import com.securerag.query.PromptBuilder;
import com.securerag.query.QueryResult;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CachingQueryServiceTest {

    @Mock EmbeddingClient embeddings;
    @Mock AuthorizationService authz;
    @Mock ChunkRepository chunks;
    @Mock LlmClient llm;

    StringRedisTemplate redis = RedisTestSupport.template();
    CachingQueryService service;

    @BeforeEach
    void setUp() {
        RedisTestSupport.flush(redis);
        service = new CachingQueryService(embeddings, authz, chunks, llm, new PromptBuilder(), 10,
                redis, new ObjectMapper(), Duration.ofSeconds(60));
        when(embeddings.embedOne(anyString())).thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds(anyString())).thenReturn(Set.of("doc_1"));
        when(chunks.searchAuthorized(any(), any(), anyInt())).thenReturn(List.of(
                new RetrievedChunk("c1", "doc_1", "Doc 1", "content", 0.1)));
        when(authz.checkPermission(anyString(), eq("doc_1"), eq(PermissionType.VIEWER))).thenReturn(true);
        when(llm.complete(anyString(), anyString())).thenReturn("answer");
    }

    @Test
    void repeatedQuestionForSameUserIsServedFromCache() {
        QueryResult first = service.answer("alice", "What was Q3 revenue?");
        QueryResult second = service.answer("alice", "  what was q3 REVENUE?  ");

        assertFalse(first.debug().cached());
        assertTrue(second.debug().cached());
        assertEquals(first.answer(), second.answer());
        assertEquals(first.sources(), second.sources());
        verify(llm, times(1)).complete(anyString(), anyString());
    }

    @Test
    void cacheIsPerUser() {
        service.answer("alice", "What was Q3 revenue?");
        QueryResult bob = service.answer("bob", "What was Q3 revenue?");
        assertFalse(bob.debug().cached());
        verify(llm, times(2)).complete(anyString(), anyString());
    }

    @Test
    void invalidateUserDropsOnlyThatUsersEntries() {
        service.answer("alice", "q");
        service.answer("bob", "q");
        service.invalidateUser("alice");
        assertFalse(service.answer("alice", "q").debug().cached());
        assertTrue(service.answer("bob", "q").debug().cached());
    }

    @Test
    void invalidateAllDropsEverything() {
        service.answer("alice", "q");
        service.invalidateAll();
        assertFalse(service.answer("alice", "q").debug().cached());
    }
}
```

- [ ] **Step 3: Run it to verify it fails**

Run: `./mvnw test -Dtest=CachingQueryServiceTest` — Expected: COMPILE FAILURE.

- [ ] **Step 4: Implement the caching subclass and register it**

`backend/src/main/java/com/securerag/cache/CachingQueryService.java`:

```java
package com.securerag.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.chunk.ChunkRepository;
import com.securerag.query.PromptBuilder;
import com.securerag.query.QueryDebug;
import com.securerag.query.QueryResult;
import com.securerag.query.QueryService;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Per-user query cache (PRD §22, §26.6). A cached entry was produced by the
 * permission-aware pipeline for this exact user; it is deleted on any
 * permission change affecting the user and expires quickly regardless.
 */
public class CachingQueryService extends QueryService {

    private static final Logger log = LoggerFactory.getLogger(CachingQueryService.class);

    private final StringRedisTemplate redis;
    private final VersionedKeys keys;
    private final ObjectMapper mapper;
    private final Duration ttl;

    public CachingQueryService(EmbeddingClient embeddings, AuthorizationService authz,
                               ChunkRepository chunks, LlmClient llm, PromptBuilder prompts, int topK,
                               StringRedisTemplate redis, ObjectMapper mapper, Duration ttl) {
        super(embeddings, authz, chunks, llm, prompts, topK);
        this.redis = redis;
        this.keys = new VersionedKeys(redis);
        this.mapper = mapper;
        this.ttl = ttl;
    }

    @Override
    public QueryResult answer(String userId, String question) {
        String hash = CachingEmbeddingClient.sha256(question.trim().toLowerCase(Locale.ROOT));
        String key = null;
        try {
            key = keys.key("query", userId, hash);
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                log.info("query cache_hit=true user_id={}", userId);
                return withCached(mapper.readValue(cached, QueryResult.class));
            }
        } catch (DataAccessException | JsonProcessingException e) {
            log.warn("Query cache unavailable, bypassing ({})", e.getMessage());
            key = null;
        }

        QueryResult result = super.answer(userId, question);

        if (key != null) {
            try {
                redis.opsForValue().set(key, mapper.writeValueAsString(result), ttl);
                String index = keys.key("querykeys", userId);
                redis.opsForSet().add(index, key);
                redis.expire(index, ttl);
            } catch (DataAccessException | JsonProcessingException e) {
                log.warn("Could not cache query result ({})", e.getMessage());
            }
        }
        return result;
    }

    @Override
    public void invalidateUser(String userId) {
        try {
            String index = keys.key("querykeys", userId);
            Set<String> members = redis.opsForSet().members(index);
            if (members != null && !members.isEmpty()) {
                redis.delete(members);
            }
            redis.delete(index);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during query invalidation ({})", e.getMessage());
        }
    }

    @Override
    public void invalidateAll() {
        try {
            keys.bump();
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during query invalidateAll ({})", e.getMessage());
        }
    }

    private static QueryResult withCached(QueryResult r) {
        QueryDebug d = r.debug();
        return new QueryResult(r.answer(), r.sources(), new QueryDebug(
                d.requestId(), d.candidateChunks(), d.authorizedChunks(),
                d.retrievalMillis(), d.llmMillis(), true));
    }
}
```

Add to `CacheConfig` (imports: `com.fasterxml.jackson.databind.ObjectMapper`, `com.securerag.ai.EmbeddingClient`, `com.securerag.ai.LlmClient`, `com.securerag.chunk.ChunkRepository`, `com.securerag.query.PromptBuilder`, `com.securerag.query.QueryService`, `org.springframework.beans.factory.annotation.Value`):

```java
    @Bean
    @Primary
    public QueryService cachingQueryService(EmbeddingClient embeddings, AuthorizationService authz,
                                            ChunkRepository chunks, LlmClient llm, PromptBuilder prompts,
                                            @Value("${securerag.top-k:10}") int topK,
                                            StringRedisTemplate redis, ObjectMapper mapper,
                                            CacheProperties props) {
        return new CachingQueryService(embeddings, authz, chunks, llm, prompts, topK,
                redis, mapper, Duration.ofSeconds(props.queryTtlSeconds()));
    }
```

(`AuthorizationService authz` here resolves to the `@Primary` caching bean from Task 5.)

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./mvnw test -Dtest=CachingQueryServiceTest` — Expected: PASS (4 tests).

- [ ] **Step 6: Commit**

```bash
cd ~/securerag
git add backend/
git commit -m "feat: add per-user query result cache with explicit invalidation"
```

---

### Task 8: Invalidation hooks, cache security tests, UI flag, README

**Files:**
- Modify: `backend/src/main/java/com/securerag/authz/PermissionService.java` (invalidate on grant/revoke), `document/DocumentService.java` (invalidate on upload)
- Test: `backend/src/test/java/com/securerag/cache/CacheSecurityTest.java`
- Modify: `frontend/lib/api.ts`, `frontend/components/DebugPanel.tsx`, `README.md`

**Interfaces:**
- Consumes: Tasks 5–7, MVP `RecordingAiTestConfig` / `RecordingLlmClient` (package `com.securerag.security`).
- Produces: every permission change calls `authz.invalidate(userId, documentId)` + `queryService.invalidateUser(userId)`; uploads call the same for the owner. `QueryDebug.cached` visible in the UI.

- [ ] **Step 1: Write the failing security test**

`backend/src/test/java/com/securerag/cache/CacheSecurityTest.java`:

```java
package com.securerag.cache;

import com.securerag.IntegrationTest;
import com.securerag.authz.AuthorizationService;
import com.securerag.query.QueryService;
import com.securerag.security.RecordingAiTestConfig;
import com.securerag.security.RecordingLlmClient;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(RecordingAiTestConfig.class)
@TestPropertySource(properties = "securerag.redis.enabled=true")
class CacheSecurityTest extends IntegrationTest {

    static final String Q3_CANARY = "CANARY-REVENUE-42M";

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", RedisTestSupport.REDIS::getHost);
        registry.add("spring.data.redis.port", () -> RedisTestSupport.REDIS.getMappedPort(6379));
    }

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RecordingLlmClient llm;
    @Autowired AuthorizationService authz;
    @Autowired QueryService queryService;
    @Autowired StringRedisTemplate redis;

    String q3DocId;

    @BeforeEach
    void seed() throws Exception {
        RedisTestSupport.flush(redis);
        llm.prompts.clear();
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));

        MvcResult upload = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", "q3.txt", "text/plain",
                                ("Q3 report. Revenue " + Q3_CANARY + ".").getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk()).andReturn();
        q3DocId = com.jayway.jsonpath.JsonPath.read(upload.getResponse().getContentAsString(), "$.id");

        mvc.perform(post("/api/documents/" + q3DocId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"alice\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        llm.prompts.clear();
    }

    private MvcResult query(String userId) throws Exception {
        return mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What were the Q3 results?\"}")
                        .header("X-User-Id", userId))
                .andExpect(status().isOk()).andReturn();
    }

    @Test
    void cachingBeansAreWired() {
        assertInstanceOf(CachingAuthorizationService.class, authz);
        assertInstanceOf(CachingQueryService.class, queryService);
    }

    @Test
    void repeatedQueryIsServedFromCacheWithoutCallingTheLlm() throws Exception {
        query("alice");
        assertEquals(1, llm.prompts.size());
        MvcResult second = query("alice");
        assertEquals(1, llm.prompts.size(), "second identical query must not reach the LLM");
        assertTrue(second.getResponse().getContentAsString().contains("\"cached\":true"));
    }

    @Test
    void aliceCachedAnswerIsNeverServedToBob() throws Exception {
        query("alice");
        assertTrue(llm.prompts.stream().anyMatch(p -> p.contains(Q3_CANARY)));

        llm.prompts.clear();
        MvcResult bob = query("bob");
        assertFalse(llm.prompts.stream().anyMatch(p -> p.contains(Q3_CANARY)),
                "SECURITY FAILURE: Bob's query reached the LLM with Alice's restricted context");
        assertEquals(QueryService.NO_ACCESS_ANSWER,
                com.jayway.jsonpath.JsonPath.read(bob.getResponse().getContentAsString(), "$.answer"));
        assertFalse(bob.getResponse().getContentAsString().contains("\"cached\":true"),
                "SECURITY FAILURE: Bob received a cached result");
    }

    @Test
    void revokeInvalidatesCachedAccessImmediately() throws Exception {
        query("alice");
        assertEquals(1, llm.prompts.size());

        mvc.perform(delete("/api/documents/" + q3DocId + "/permissions/alice")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());

        llm.prompts.clear();
        MvcResult after = query("alice");
        assertTrue(llm.prompts.isEmpty(), "no authorized context ⇒ no LLM call");
        assertEquals(QueryService.NO_ACCESS_ANSWER,
                com.jayway.jsonpath.JsonPath.read(after.getResponse().getContentAsString(), "$.answer"));
        assertFalse(after.getResponse().getContentAsString().contains("\"cached\":true"),
                "SECURITY FAILURE: revoked user served a cached answer");
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./mvnw test -Dtest=CacheSecurityTest` — Expected: `revokeInvalidatesCachedAccessImmediately` FAILS (cached answer still served) and possibly `cachingBeansAreWired` passes; the rest may pass — the missing piece is the invalidation hooks.

- [ ] **Step 3: Add the invalidation hooks**

In `backend/src/main/java/com/securerag/authz/PermissionService.java` add a `QueryService queryService` constructor dependency (import `com.securerag.query.QueryService`) and change `grant`/`revoke`:

```java
    public void grant(User actor, String documentId, String targetUserId, PermissionType permission) {
        requireCanManage(actor, documentId);
        users.findById(targetUserId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown user: " + targetUserId));
        permissions.upsert(targetUserId, documentId, permission);
        authz.invalidate(targetUserId, documentId);
        queryService.invalidateUser(targetUserId);
    }

    public void revoke(User actor, String documentId, String targetUserId) {
        requireCanManage(actor, documentId);
        permissions.delete(targetUserId, documentId);
        authz.invalidate(targetUserId, documentId);
        queryService.invalidateUser(targetUserId);
    }
```

In `DocumentService` add constructor dependencies `AuthorizationService authz` and `QueryService queryService` (imports `com.securerag.authz.AuthorizationService`, `com.securerag.query.QueryService`) and, right before `return documents.findById(id).orElseThrow();` in `upload`:

```java
        authz.invalidate(owner.id(), id);       // owner's accessible-document set changed
        queryService.invalidateUser(owner.id());
```

(`QueryService` does not depend on `DocumentService` or `PermissionService`, so no bean cycle.)

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./mvnw test` — Expected: `CacheSecurityTest` PASS (4 tests) and the whole suite green, including the MVP `SecurityScenarioTest`.

- [ ] **Step 5: Frontend — show cache hits**

In `frontend/lib/api.ts` add `cached: boolean;` to `QueryDebug`. In `frontend/components/DebugPanel.tsx` replace the `<p>` inside `{open && (...)}` with:

```tsx
        <p className="mt-1">
          {debug.candidateChunks} vector candidates → {debug.authorizedChunks}{" "}
          authorized chunks · retrieval {debug.retrievalMillis}ms · LLM{" "}
          {debug.llmMillis}ms{debug.cached ? " · served from cache" : ""} · request{" "}
          {debug.requestId}
        </p>
```

Run: `cd ~/securerag/frontend && npm test && npm run build` — Expected: green.

- [ ] **Step 6: README — Redis section**

Append to `README.md`:

```markdown
## Caching (Redis)

```bash
docker compose up -d                         # also starts redis on localhost:6379
cd backend && REDIS_ENABLED=true SPRING_PROFILES_ACTIVE=seed ./mvnw spring-boot:run
```

Caches: permission checks (5 min), per-user query results (60 s), embeddings (24 h).
Every key includes the user id; grants, revokes and uploads invalidate the affected
user immediately; `invalidateAll()` bumps a global version for broad changes.
PostgreSQL stays authoritative — if Redis is down the app bypasses the cache.
Ask the same question twice as Alice and open "Show authorization debug" to see
"served from cache"; ask as Bob and note he never receives Alice's cached answer.
```

- [ ] **Step 7: Commit**

```bash
cd ~/securerag
git add backend/ frontend/ README.md
git commit -m "feat: invalidate caches on permission changes and prove cache isolation between users"
```

---

## Self-Review

**Spec coverage:** §4.1–4.4 (flow, event, publisher, worker) → Tasks 1–3; §4.5 topology → Task 3 (`autoStartup`) + README in Task 4; §4.6 API/UI → Task 4; §4.7 failure modes → Task 3 error handler (retry, not-retryable, DLT), Task 4 (503 on publish failure, 422 on ingestion failure); §5.1–5.3 caches, keys, invalidation → Tasks 5–8; §5.4 security rules 1–5 → `CacheSecurityTest` (rules 1, 2), TTL assertions in Task 5 (rule 3), fail-open tests in Tasks 5–6 (rule 4), retrieval untouched — no task edits `ChunkRepository` or the recheck (rule 5); §5.5 wiring → Tasks 5–7; §5.6 observability → `cache_hit` log line in Task 7, worker/publisher logs in Tasks 2–3; §6 configuration → Tasks 1 and 5; §7 test plan → every listed test exists by name; §8 acceptance → Task 4 Step 4 and Task 8 Step 4 run the full suite with each feature enabled in its own context.

**Placeholder scan:** none — every step has the code or the exact command.

**Type consistency:** `EventPublisher.publishDocumentUploaded(DocumentUploadedEvent)` (Tasks 2–4); `IngestionHandler.handle(DocumentUploadedEvent)` (Tasks 2–4); `AuthorizationService.invalidate(String,String)` / `invalidateAll()` (Tasks 5, 8); `QueryService.invalidateUser(String)` / `invalidateAll()` (Tasks 7, 8); `QueryDebug` six-arg record (Task 7, `CachingQueryService.withCached`); `CacheProperties(int,int,int)` positional order `authz, query, embedding` (Tasks 5–7 and the `AiClientConfigTest` update in Task 6); `RedisTestSupport.template()/template(host,port)/flush()` (Tasks 5–8).
