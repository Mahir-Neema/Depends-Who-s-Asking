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

Optional: `export OPENAI_API_KEY=sk-...` before starting the backend to use
real embeddings (`text-embedding-3-small`) and a real LLM. Without a key the
system uses deterministic fake embeddings and an echo LLM — the authorization
behavior is identical either way. **If you switch between fake and real
embeddings, reseed** (stop the backend, `docker compose down -v`,
`docker compose up -d`, start again) so stored vectors match the query
embedding model.

## The demo (PRD §20)

Seeded users: Admin, Alice, Bob, Charlie.
- **Q3 Financials**: Alice → viewer, Charlie → owner, Bob → no access
- **Engineering Roadmap**: Bob → viewer, Alice → no access

1. Select **Alice**, ask *"What were the company's Q3 results?"* → answer
   grounded in Q3 Financials, source cited.
2. Select **Bob**, same question → no financial content, no Q3 source.
   Open "Show authorization debug" to see candidates vs. authorized chunks.
3. In **Admin** (as Admin), grant Bob VIEWER on Q3 Financials and re-ask as
   Bob — he now gets the answer. Revoke to reverse it, effective immediately.

## Tests

```bash
cd backend && ./mvnw test        # includes the security suite (SecurityScenarioTest)
cd frontend && npm test
```

## Architecture notes

- `AuthorizationService` (backend `authz/`) is the ReBAC seam: replace
  `RelationalAuthorizationService` with an OpenFGA/SpiceDB adapter in Phase 5.
- `IngestionService.ingest(documentId, filename, bytes)` is the Kafka seam:
  a Phase 4 consumer calls it instead of the upload request thread.
- Retrieval pre-filters by allowed document IDs inside the pgvector query and
  rechecks each chunk afterwards (defense in depth). An empty allowlist
  returns no results — never an unfiltered search.
