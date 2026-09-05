# Spec: SecureRAG Phase 4 — Kafka Ingestion + Redis Caching (Spring Boot)

> **Parent spec:** `2026-09-02-securerag-prd.md` — this document details PRD §21 (Kafka), §22 (Redis), §26 requirements 6–7, §27's cache test case, and §29 (availability/scalability) for the Java/Spring Boot implementation built by `docs/superpowers/plans/2026-09-02-securerag-mvp.md`. Everything not mentioned here is unchanged from the MVP.

## 1. Overview

Phase 4 makes ingestion asynchronous and adds caching, **without changing any authorization semantics**. Two independent parts:

- **Part A — Kafka:** the upload request stores the file and a `PENDING` document row, then publishes a `DOCUMENT_UPLOADED` event. A worker consumes it and runs the existing `IngestionService.ingest(documentId, filename, bytes)` seam. Retries, then dead-letter.
- **Part B — Redis:** caches for authorization decisions, query results, and embeddings, layered as decorators around the existing `AuthorizationService`, `QueryService`, and `EmbeddingClient`. PostgreSQL remains the source of truth; every permission change invalidates.

Both parts are **opt-in by configuration**. With `KAFKA_ENABLED=false` and `REDIS_ENABLED=false` (the defaults) the system behaves exactly as the MVP.

## 2. Goals

1. Uploads return immediately; large documents no longer block the API thread (§21 benefits).
2. Ingestion can be retried and scaled horizontally by running more worker instances (§29).
3. Permission-check, query, and embedding latency drop on repeated requests (§22).
4. Cached data never crosses a user boundary and never outlives a permission change (§26.6, §26.7).
5. Existing documents remain queryable while new ones are being ingested (§29).

## 3. Non-Goals

- Exactly-once processing, custom partitioning, schema registry, Kafka Streams.
- Redis Cluster/Sentinel, session cache (the MVP has no sessions), caching of chunk content.
- ReBAC (Phase 5 spec).

## 4. Part A — Asynchronous ingestion with Kafka

### 4.1 Flow

```text
POST /api/documents (admin)
  ↓ store file at securerag.upload-dir/<docId>
  ↓ INSERT documents(status='PENDING')
  ↓ EventPublisher.publishDocumentUploaded(event)      ← Kafka or inline
  ↓ 200 {id, status: "PENDING"}                         (READY when inline)

Kafka topic document-uploaded (key = documentId)
  ↓ DocumentUploadedListener (@KafkaListener)
  ↓ IngestionHandler.handle(event)
       find document → skip if READY → read bytes from storage_path
       → IngestionService.ingest(id, name, bytes)      (existing seam)
       → status READY | FAILED
  on failure: retry ×3 with 1s backoff → document-uploaded.DLT
```

### 4.2 Event contract

Exactly PRD §21:

```json
{ "event": "DOCUMENT_UPLOADED", "documentId": "doc_123", "tenantId": "tenant_1" }
```

- Topic: `document-uploaded` (configurable). Dead-letter topic: `document-uploaded.DLT` (Spring Kafka's default suffix).
- Key: `documentId` (ordering per document; not required for correctness).
- Value: UTF-8 JSON, `String` serializers on both sides.
- Only ids travel on the wire. The worker reads bytes from the document's `storage_path`, so the file store must be reachable by worker instances (local disk in dev; shared volume or object storage in prod — out of scope).

### 4.3 Publisher abstraction

```java
public interface EventPublisher {
    void publishDocumentUploaded(DocumentUploadedEvent event);
}
```

| Implementation | Selected when | Behavior |
|---|---|---|
| `InlineEventPublisher` | `securerag.kafka.enabled=false` (default) | Calls `IngestionHandler.handle(event)` synchronously — the MVP behavior. |
| `KafkaEventPublisher` | `securerag.kafka.enabled=true` | `KafkaTemplate.send(topic, key, json)`, waits for the broker ack (10s); on failure the upload request fails with 503 and the document stays `PENDING` for manual retry. |

### 4.4 Worker

- `DocumentUploadedListener` is a `@KafkaListener` on the topic, present only when `securerag.kafka.enabled=true`; its `autoStartup` follows `securerag.kafka.consumer-enabled` (default `true`) so an API-only instance can disable consumption and dedicated worker instances can run with the API disabled from routing (or simply on another port).
- **Idempotent handler:** delivery is at-least-once; a redelivered event for a document already `READY` is a no-op. `ingest` itself is transactional per document (chunks + status in one connection), so a retry after a mid-way failure restarts cleanly.
- **Retry policy:** `DefaultErrorHandler` with `FixedBackOff(1000 ms, 2 retries)` = 3 attempts, then `DeadLetterPublishingRecoverer` republishes the original record to the DLT with exception headers. Malformed events and unknown document ids (`IllegalArgumentException`) are **not** retried — straight to DLT.
- **Status transitions:** `PENDING → READY` on success; `PENDING → FAILED` on the final failed attempt (set by `IngestionService`). A `FAILED` document is visible to admins with its status and can be re-uploaded.
- Offsets are committed per record after the handler returns (`ack-mode: record`, `enable-auto-commit=false`).

### 4.5 Deployment topology

| Setup | Properties |
|---|---|
| Single process (dev, demo) | `KAFKA_ENABLED=true` — the same JVM publishes and consumes. |
| API + N workers | API: `KAFKA_ENABLED=true KAFKA_CONSUMER_ENABLED=false`; each worker: `KAFKA_ENABLED=true` (+ `SERVER_PORT=0` to avoid port clashes). Workers share the consumer group `securerag-ingestion`; partitions (3 by default) bound parallelism. |

### 4.6 API and UI changes

- `POST /api/documents` unchanged in shape; `status` is `PENDING` under Kafka.
- **New** `GET /api/documents/{documentId}` → `{id, name, ownerId, status}`; admins see any document, other users only documents they can read (404 otherwise — existence is not leaked).
- Admin UI upload form polls the new endpoint every second (≤60s) and shows READY / FAILED / still processing.
- `GET /api/documents` continues to list `PENDING`/`FAILED` documents for admins so they can see ingestion state.

### 4.7 Failure modes

| Failure | Behavior |
|---|---|
| Kafka unreachable at upload | 503; file stored; row `PENDING`; no event. Admin re-uploads (or a future "re-enqueue" endpoint). |
| Worker crashes mid-ingest | Offset not committed → redelivered to another worker; handler idempotency + per-document transaction make this safe. |
| Extraction/embedding error | 3 attempts → DLT; document `FAILED`. |
| OpenAI rate limit | Same retry path; backoff is short by design (demo); tune `FixedBackOff` for prod. |
| Malformed message | No retry; DLT with `reason` header. |

## 5. Part B — Redis caching

### 5.1 What is cached

| Cache | Key (all prefixed `securerag:v{version}:`) | Value | TTL (default) | Invalidated by |
|---|---|---|---|---|
| Permission check | `authz:check:{userId}:{documentId}:{PERMISSION}` | `"1"`/`"0"` | 300 s | grant/revoke for that user+doc; version bump |
| Accessible documents | `authz:docs:{userId}` | comma-joined document ids | 300 s | grant/revoke for that user; upload by that user; version bump |
| Query result | `query:{userId}:{sha256(normalized question)}` + index set `querykeys:{userId}` | `QueryResult` JSON | 60 s | any permission change affecting the user (deletes all of that user's query keys); version bump |
| Embedding | `securerag:emb:{model}:{sha256(text)}` (**not** versioned — no auth semantics) | comma-joined floats | 24 h | never (content-addressed) |

Normalized question = trimmed, lower-cased. Same question, different users → different keys, always.

### 5.2 Version counter

`securerag:version` (integer). Every versioned key embeds the current value, so `INCR securerag:version` invalidates all authorization and query entries at once (old keys expire on their own). Used for changes with broad or unknown blast radius — Phase 5's group-membership changes call it. Cost: one `GET` per cache access.

### 5.3 Invalidation rules

| Event | Calls |
|---|---|
| Grant/revoke `userId` on `documentId` | `authz.invalidate(userId, documentId)`; `queryService.invalidateUser(userId)` |
| Upload by `ownerId` | `authz.invalidate(ownerId, documentId)`; `queryService.invalidateUser(ownerId)` |
| Broad change (Phase 5 membership, subject grants) | `authz.invalidateAll()`; `queryService.invalidateAll()` (version bump) |

`AuthorizationService` gains `default void invalidate(String userId, String documentId) {}` and `default void invalidateAll() {}`; `QueryService` gains no-op `invalidateUser`/`invalidateAll`. Callers always invoke them; only the caching decorators do anything.

### 5.4 Security requirements (restating PRD §26.6–26.7 as testable rules)

1. A query result cached for Alice must never be returned to Bob (per-user keys — `CacheSecurityTest`).
2. After a revoke, the user's very next query must not use cached authorization or cached answers (`CacheSecurityTest`).
3. Cached authorization answers expire even without invalidation (TTL ≤ 5 min).
4. If Redis is unreachable, caches **fail open to the database** (bypass with a warning), never to a stale or default-allow answer.
5. Nothing in the cache layer touches retrieval: the pre-filter (`ChunkRepository.searchAuthorized`) and post-filter (`QueryService` recheck) are untouched; the cached `QueryResult` was itself produced by that pipeline for that user.

### 5.5 Bean wiring

- `RelationalAuthorizationService` is named `baseAuthorizationService`. When `securerag.redis.enabled=true`, `CacheConfig` declares a `@Primary AuthorizationService` = `CachingAuthorizationService(base, redis)`; every injection point (query pipeline, permission management) transparently gets the cached one.
- `CachingQueryService extends QueryService` and is declared `@Primary` under the same condition; `CachingEmbeddingClient` wraps the embedding client inside `AiClientConfig`.
- Lettuce via `spring-boot-starter-data-redis`; connections are lazy, so the starter's presence does not affect a Redis-less run.

### 5.6 Observability

Query log line gains `cache_hit=true|false`; caching decorators log at DEBUG per key; the worker logs `document`, `attempt`, and outcome; DLT records carry Spring's exception headers.

## 6. Configuration

| Property | Env | Default | Meaning |
|---|---|---|---|
| `securerag.kafka.enabled` | `KAFKA_ENABLED` | `false` | Kafka publisher + listener on |
| `securerag.kafka.consumer-enabled` | `KAFKA_CONSUMER_ENABLED` | `true` | Listener auto-start (when enabled) |
| `securerag.kafka.topic` | — | `document-uploaded` | Topic (DLT = topic + `.DLT`) |
| `spring.kafka.bootstrap-servers` | `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Brokers |
| `spring.kafka.consumer.group-id` | — | `securerag-ingestion` | Consumer group |
| `securerag.redis.enabled` | `REDIS_ENABLED` | `false` | Caching on |
| `spring.data.redis.host` / `.port` | `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis |
| `securerag.cache.authz-ttl-seconds` | — | `300` | Permission cache TTL |
| `securerag.cache.query-ttl-seconds` | — | `60` | Query cache TTL |
| `securerag.cache.embedding-ttl-seconds` | — | `86400` | Embedding cache TTL |

Docker Compose adds `kafka` (apache/kafka 3.8, KRaft, single node, `localhost:9092`) and `redis` (redis:7-alpine, `6379`).

## 7. Test plan

| Area | Test | Proves |
|---|---|---|
| Event | `DocumentUploadedEventTest` | Wire format = §21; wrong type rejected |
| Handler | `IngestionHandlerTest` | Reads stored file, ingests, READY; READY skipped; unknown id rejected |
| Kafka | `KafkaIngestionIntegrationTest` (Testcontainers Kafka) | publish → listener → READY; unknown-doc event lands on DLT |
| API | `AsyncUploadApiTest` (recording publisher) | Upload returns PENDING + one event; `GET /api/documents/{id}` access rules; READY docs stay queryable |
| Authz cache | `CachingAuthorizationServiceTest` (Testcontainers Redis) | hit/miss counts, TTL set, `invalidate`, `invalidateAll`, Redis-down bypass |
| Embedding cache | `CachingEmbeddingClientTest` | content-addressed hit/miss, batch order preserved |
| Query cache | `CachingQueryServiceTest` | per-user keys, `cached=true` on hit, `invalidateUser` |
| Security | `CacheSecurityTest` (Redis + recording LLM) | §27 "Cached result belongs to Alice → Bob cannot receive it"; revoke invalidates; canaries never in Bob's prompts |

## 8. Acceptance criteria

- With `KAFKA_ENABLED=true`, uploading a document returns `PENDING` within 200 ms and the document becomes `READY` without further API calls; killing the worker mid-way and restarting it completes ingestion.
- With `REDIS_ENABLED=true`, a repeated identical query for the same user returns `debug.cached=true` and makes no LLM call; the same question from another user is answered independently.
- The MVP security suite (`SecurityScenarioTest`) passes unchanged with both features enabled.
- All defaults off → all MVP tests pass unchanged.

## 9. Future

Object storage for uploads (so workers don't need shared disk); a "re-enqueue failed" admin endpoint; consumer lag metrics; per-tenant key prefixes once user ids are tenant-scoped.
