# Spec: SecureRAG Phase 5 — Relationship-Based Access Control with OpenFGA (Spring Boot)

> **Parent spec:** `2026-09-02-securerag-prd.md` — this document details PRD §13–14 (authorization architecture, future ReBAC model) and §31 Phase 5 for the Java/Spring Boot implementation built by `docs/superpowers/plans/2026-09-02-securerag-mvp.md`. It assumes the MVP; Phase 4 (`2026-09-05-securerag-phase4-kafka-redis.md`) is optional — where it is present, this phase plugs into its cache-invalidation hooks.

## 1. Overview

The MVP answers "can Alice read document X?" from a `permissions(user_id, document_id, permission)` table. Phase 5 replaces that lookup with a **Zanzibar-style relationship graph** evaluated by **OpenFGA**, so access can flow through groups and projects:

```text
Alice → member → group:finance
group:finance#member → viewer → document:q3-financials
⇒ Alice can view q3-financials
```

The RAG layer does not change (§13, §14): `QueryService`, `ChunkRepository.searchAuthorized`, and the post-filter recheck keep calling `AuthorizationService.checkPermission` / `listAccessibleDocumentIds`; only the implementation behind that interface is swapped by configuration.

## 2. Goals

1. Support the PRD §14 relationships: `user → member → group`, `group → viewer/editor → document`, `user → member → project`, `project → editor/viewer → document`, nested `group#member → member → project`.
2. Keep `VIEWER < EDITOR < OWNER` semantics and implicit document-owner rights.
3. Switch backends with one property; the full MVP test suite passes against **both** backends.
4. Permission changes through groups take effect on the very next query (no stale caches).
5. Provide a migration from the relational table and a demo where Alice's access to Q3 Financials comes only through the Finance group.

## 3. Non-Goals

- A production-grade Zanzibar deployment (§5): no HA OpenFGA, no consistency tokens/zookies, no conditional tuples.
- The `user → manager → user` relation from §14 — it needs a tuple-to-userset design decision (do managers inherit reports' access?) that the PRD leaves open; listed under Future.
- SpiceDB adapter (the `AuthorizationService` seam makes it a follow-up).
- Syncing external ACLs (Google Drive, Slack — §34).

## 4. Authorization model

OpenFGA DSL (`src/main/resources/openfga/model.fga`, documentation; the JSON form is what the app writes):

```text
model
  schema 1.1

type user

type group
  relations
    define member: [user]

type project
  relations
    define member: [user, group#member]

type document
  relations
    define owner: [user]
    define editor: [user, group#member, project#member] or owner
    define viewer: [user, group#member, project#member] or editor
```

Semantics:

| Question | Resolves via |
|---|---|
| Is `user:alice` `viewer` of `document:d`? | direct viewer tuple, or editor (→ or owner), or membership in a group/project that holds viewer/editor |
| `PermissionType.VIEWER/EDITOR/OWNER` | relations `viewer/editor/owner` — hierarchy is expressed in the model (`editor ... or owner`, `viewer ... or editor`), so a single `check` answers "at least X" |
| Document owner | `document:d#owner@user:<owner_id>` tuple, written at upload (`registerOwner`) |
| List Alice's readable documents | `ListObjects(type=document, relation=viewer, user=user:alice)` |

## 5. Subjects and identifiers

Subjects are strings in OpenFGA syntax; the API accepts and returns them verbatim:

| Subject | Meaning | Allowed as grantee | Allowed as member |
|---|---|---|---|
| `user:<id>` | a user | yes | of group or project |
| `group:<id>#member` | all members of a group | yes | of project |
| `project:<id>#member` | all members of a project | yes | no |

Ids match `[A-Za-z0-9_.@-]+` (document ids `doc_<uuid>` qualify). Containers (`group:<id>`, `project:<id>`) are created implicitly by their first membership tuple; there is no group table in Postgres in this phase.

## 6. Components

```text
                       AuthorizationService (interface, unchanged)
                     ┌──────────────┴───────────────┐
   RelationalAuthorizationService          OpenFgaAuthorizationService
   (permissions table + owner_id)          (check / list-objects via OpenFgaClient)
                     └──────────────┬───────────────┘
                    [optional] CachingAuthorizationService (Phase 4)

                       PermissionStore (new interface: management side)
                     ┌──────────────┴───────────────┐
   RelationalPermissionStore               OpenFgaPermissionStore
   (user subjects only; membership          (tuples; grant replaces level;
    ops → UnsupportedSubjectException)       registerOwner; add/remove/list members)
```

- **`OpenFgaClient`** — thin `RestClient` wrapper over the OpenFGA HTTP API: `ensureStore(name)` (find-or-create by name), `writeModel(json)` (writes a model version at startup; models are immutable so the newest wins), `write`/`delete` (idempotent via a `read` first — OpenFGA rejects duplicate writes and missing deletes), `check`, `listObjects`, `readObject`.
- **`PermissionStore`** separates *management* (who is granted what) from *decision* (`AuthorizationService`) so the RAG path never depends on management code. The MVP's `PermissionService` becomes the orchestrator over `PermissionStore` and stays the single place that enforces "admin or document owner can manage".
- **Backend switch:** `securerag.authz.backend=relational|openfga`. Exactly one `AuthorizationService` named `baseAuthorizationService` and one `PermissionStore` exist per backend; Phase 4's cache wraps whichever is present.

## 7. Source of truth and consistency

| Data | Backend = relational | Backend = openfga |
|---|---|---|
| Users, documents, chunks, `owner_id` | PostgreSQL | PostgreSQL |
| Grants | `permissions` table | OpenFGA tuples (`permissions` table retained but unused) |
| Group/project membership | n/a (400) | OpenFGA tuples |
| OpenFGA's own storage | — | Postgres database `openfga` (same server, separate DB) |

- OpenFGA is the authoritative grant store when selected; §22's "Redis is not the source of truth" still holds — caches wrap it.
- Reads after writes are immediate (no OpenFGA check-cache configured), which is what makes "revoke → next query denied" hold.
- **Migration** (`fga-migrate` profile): for every document write `owner`; for every `permissions` row write the matching relation. Idempotent — re-running is safe.
- **Grant replaces level:** granting `EDITOR` to a subject that has `VIEWER` deletes the `viewer` tuple and writes `editor`, mirroring the relational upsert.

## 8. API

Extended (backward compatible):

| Endpoint | Body / params | Notes |
|---|---|---|
| `POST /api/documents/{id}/permissions` | `{userId, permission}` **or** `{subject, permission}` | `userId` ⇒ `user:<id>`; admin or owner only; unknown user → 404; invalid subject → 400; non-user subject on relational backend → 400 |
| `DELETE /api/documents/{id}/permissions/{userId}` | — | unchanged |
| `DELETE /api/documents/{id}/permissions?subject=…` | query param (URL-encoded, `#` → `%23`) | any subject |
| `GET /api/documents/{id}/permissions` | — | rows `{subject, userId|null, permission}`; owner shown as `{subject:"user:<owner>", permission:"OWNER"}` under openfga |
| `POST /api/{groups\|projects}/{id}/members` | `{subject}` | admin only; `user:…` for groups, `user:…` or `group:…#member` for projects |
| `DELETE /api/{groups\|projects}/{id}/members?subject=…` | — | admin only |
| `GET /api/{groups\|projects}/{id}/members` | — | admin only; list of subjects |

Security rules from the MVP still apply: all checks server-side; a non-admin non-owner cannot grant (403); a user cannot add themselves to a group (admin only).

## 9. Cache interplay (when Phase 4 is present)

| Change | Invalidation |
|---|---|
| Grant/revoke `user:<id>` | `authz.invalidate(id, doc)`, `queryService.invalidateUser(id)` (as in Phase 4) |
| Grant/revoke a `group`/`project` subject | `authz.invalidateAll()`, `queryService.invalidateAll()` — blast radius is every member |
| Add/remove member | `authz.invalidateAll()`, `queryService.invalidateAll()` |

Without Phase 4 these calls hit the interface's no-op defaults (this phase adds them if missing).

## 10. Deployment

Docker Compose additions: `openfga` (HTTP on host port **8090** — 8080 is the API, 3000 is the frontend; playground disabled), backed by a second Postgres database `openfga` created by an init script on first start, with a one-shot `openfga-migrate` service that runs OpenFGA's schema migration before `openfga` starts. Postgres gains a `pg_isready` healthcheck so the ordering is reliable. Existing volumes: create the DB once with `docker compose exec postgres createdb -U securerag openfga`.

Dev: `AUTHZ_BACKEND=openfga` selects the backend; the app finds-or-creates the store `securerag` and writes the model on startup, so no ids need to be copied around.

## 11. Security requirements and test cases

1. **RAG layer unchanged:** the MVP `SecurityScenarioTest` passes against the openfga backend with only a property change (`RebacSecurityTest` reruns it with group-based grants).
2. **Group path is real:** Alice with no direct grant but `group:finance` membership sees Q3 context; Bob (not a member) never sees the canary in any prompt.
3. **Removal is immediate:** removing Alice from `finance` → her next query has no Q3 context; same for revoking the group's grant.
4. **No self-service:** a non-admin calling membership endpoints gets 403; a non-owner granting gets 403; invalid subjects 400.
5. **Hierarchy preserved:** `EDITOR` via project implies `VIEWER`; `OWNER` implies both; owner-of-record has `OWNER` without any explicit grant.
6. **Indirect questioning** probes from §27 pass for a user whose only access is via a group they were just removed from.

## 12. Demo scenario (extends PRD §20)

```text
seed-rebac:
  group:finance        ← member: alice
  project:apollo       ← member: bob
  document:q3          ← viewer: group:finance#member   (alice's direct grant removed)
  document:roadmap     ← editor: project:apollo#member  (bob's direct grant removed)
```

1. Alice asks about Q3 → answer (via Finance). Admin removes Alice from Finance → same question → nothing.
2. Admin adds Bob to Finance → Bob can now answer Q3 too; remove → gone.
3. Admin panel shows "Team access" rows (`group:finance#member · VIEWER`) alongside user rows.

## 13. Configuration

| Property | Env | Default |
|---|---|---|
| `securerag.authz.backend` | `AUTHZ_BACKEND` | `relational` |
| `securerag.openfga.url` | `OPENFGA_URL` | `http://localhost:8090` |
| `securerag.openfga.store-name` | `OPENFGA_STORE_NAME` | `securerag` |

## 14. Acceptance criteria

- `AUTHZ_BACKEND=openfga` + `seed` + `fga-migrate` + `seed-rebac`: the §12 demo runs end-to-end in the UI.
- Whole backend test suite green with both backends; `RebacApiTest`/`RebacSecurityTest` green.
- Switching back to `relational` restores MVP behavior (grants made via OpenFGA are not mirrored — documented).

## 15. Future

`user → manager → user` (e.g. `define viewer: … or viewer from manager_of` once the intended semantics are decided); SpiceDB adapter behind the same interfaces; group/project directory tables with names and admins; external ACL sync (§34) writing tuples; OpenFGA consistency tokens for read-your-writes across replicas.
