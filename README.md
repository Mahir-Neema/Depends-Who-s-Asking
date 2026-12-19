# SecureRAG

A permissions-aware RAG platform: semantic search decides what is *useful*,
authorization decides what is *allowed*. Unauthorized documents never reach
the LLM prompt. See `docs/superpowers/specs/2026-09-02-securerag-prd.md`.

## Quickstart

Requirements: Docker, Java 21+, Node 20+.

```bash
docker compose up -d                                   # PostgreSQL + pgvector
cd backend && SPRING_PROFILES_ACTIVE=seed ./mvnw spring-boot:run
cd frontend && npm install && npm run dev              # separate terminal
```

Open http://localhost:3000.

Optional: `export OPENAI_API_KEY=sk-...` or `export GEMINI_API_KEY=...` before starting the backend to use
real embeddings and LLM. Without a key the system uses deterministic fake embeddings and an echo LLM.

## The demo (PRD §20)

Seeded users: Admin, Alice, Bob, Charlie.
- **Q3 Financials**: Alice → viewer, Charlie → owner, Bob → no access
- **Engineering Roadmap**: Bob → viewer, Alice → no access

1. Select **Alice**, ask *"What were the company's Q3 results?"* → answer
   grounded in Q3 Financials, source cited.
2. Select **Bob**, same question → no financial content, no Q3 source.
   Open "Show authorization trace" to see candidates vs. authorized chunks.
3. In **Admin** (as Admin), grant Bob VIEWER on Q3 Financials and re-ask as
   Bob — he now gets the answer. Revoke to reverse it, effective immediately.

## Asynchronous ingestion (Kafka / Aiven Kafka)

```bash
# Local Kafka (or set Aiven Kafka env vars below)
cd backend && KAFKA_ENABLED=true SPRING_PROFILES_ACTIVE=seed ./mvnw spring-boot:run
```

Uploads return `status: "PENDING"`; the in-process listener ingests them asynchronously and the UI polls `GET /api/documents/{id}` until `READY`. Failed events retry 3× before routing to `document-uploaded.DLT`.

For **Aiven Kafka** (managed cloud):
```bash
export KAFKA_ENABLED=true
export KAFKA_BOOTSTRAP_SERVERS=your-aiven-host:port
export KAFKA_SECURITY_PROTOCOL=SASL_SSL
export KAFKA_SASL_MECHANISM=SCRAM-SHA-256 # or PLAIN
export KAFKA_SASL_JAAS_CONFIG='org.apache.kafka.common.security.scram.ScramLoginModule required username="avnadmin" password="secret";'
```

## Caching (Redis / Upstash Redis)

```bash
cd backend && REDIS_ENABLED=true SPRING_PROFILES_ACTIVE=seed ./mvnw spring-boot:run
```

Caches:
- **Permission checks**: TTL 5 min, invalidated on grant/revoke/upload
- **Per-user query results**: TTL 60 s, invalidated on permission changes
- **Content-addressed embeddings**: TTL 24 h, shared across users

For **Upstash Redis** (managed cloud):
```bash
export REDIS_ENABLED=true
export REDIS_URL=rediss://default:your-password@your-upstash-host:6379
```

Ask the same question twice as Alice and open "Show authorization trace" to see the "Cached (Redis)" indicator. Bob will never receive Alice's cached results.

## Relationship-based access (OpenFGA)

```bash
docker compose down -v && docker compose up -d      # fresh volume creates the 'openfga' database
# existing volume instead: docker compose exec postgres createdb -U securerag openfga && docker compose up -d
cd backend && AUTHZ_BACKEND=openfga SPRING_PROFILES_ACTIVE=seed,seed-rebac ./mvnw spring-boot:run
```

Model (`backend/src/main/resources/openfga/model.fga`): users are members of groups;
groups or users are members of projects; documents have `owner`, `editor` (or owner),
`viewer` (or editor), each grantable to users, `group:<id>#member`, or `project:<id>#member`.

Demo: Alice can answer Q3 questions only because she is in `group:finance`; Bob can edit
the roadmap only through `project:apollo`. In Admin → "Groups & projects", remove Alice
from `finance` and ask again as Alice — nothing. Add Bob to `finance` — he can now answer.

Migrating an existing relational install: `AUTHZ_BACKEND=openfga SPRING_PROFILES_ACTIVE=fga-migrate ./mvnw spring-boot:run`
(idempotent; copies owners and the `permissions` table into tuples).

API additions: grants accept `{"subject": "group:finance#member", "permission": "VIEWER"}`;
`DELETE /api/documents/{id}/permissions?subject=…`; `POST|GET|DELETE /api/{groups|projects}/{id}/members`.

## Tests

```bash
cd backend && ./mvnw test        # full suite (unit, integration, security scenarios)
cd frontend && npm test
```

## Architecture notes

- `AuthorizationService` (backend `authz/`) supports pluggable backends: `RelationalAuthorizationService` (default) and `OpenFgaAuthorizationService` (ReBAC via OpenFGA).
- `PermissionStore` separates permission and membership management from authorization decisions.
- `EventPublisher` / `IngestionHandler` decouples upload ingestion via Kafka events.
- Caching layer (`CachingAuthorizationService`, `CachingQueryService`, `CachingEmbeddingClient`) provides Redis-backed performance while maintaining instant cache invalidation upon any permission or membership mutation.
- Retrieval pre-filters by allowed document IDs inside the pgvector query and
  rechecks each chunk afterwards (defense in depth).
