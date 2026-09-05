# PRD: Permissions-Aware RAG Platform

## 1. Product Overview

**Product Name:** SecureRAG

SecureRAG is a permissions-aware Retrieval-Augmented Generation platform that allows users to ask natural-language questions over a shared enterprise document collection while ensuring that the RAG pipeline never provides the LLM with information the requesting user is not authorized to access.

The system combines semantic search with document-level authorization. A user may receive different answers to the same question depending on their access permissions.

The MVP will use a conventional relational permission model backed by PostgreSQL and pgvector. The architecture will be designed so that the permission system can later evolve into a Zanzibar/ReBAC-style authorization model for complex enterprise access relationships.

---

# 2. Problem Statement

Traditional RAG systems retrieve documents based primarily on semantic similarity:

```text
User Question
      ↓
Embedding
      ↓
Vector Search
      ↓
Top-K Documents
      ↓
LLM
      ↓
Answer
```

This creates a security problem.

A document may be highly relevant to a user's question but still be inaccessible to that user. If that document is retrieved and passed to the LLM, sensitive information can leak through the generated response.

For example:

```text
Q: What was our Q3 revenue?

Alice:
Can access → Q3 Financials
→ RAG retrieves financial document
→ LLM answers with revenue

Bob:
Cannot access → Q3 Financials
→ financial document must not be retrieved
→ LLM must not see or use that information
```

The system therefore needs to make authorization a first-class part of the retrieval pipeline.

---

# 3. Product Goal

Build a RAG system where:

> **Semantic relevance determines what information is useful, while authorization determines what information is allowed to be used.**

The system should guarantee that unauthorized documents are excluded before their content is included in the LLM context.

---

# 4. Goals

### Primary Goals

1. Build a working end-to-end RAG pipeline.
2. Support document upload and ingestion.
3. Chunk and embed documents using `text-embedding-3-small` or equivalent.
4. Store embeddings using PostgreSQL + pgvector.
5. Implement user/document permissions.
6. Apply permissions during retrieval.
7. Ensure only authorized chunks reach the LLM.
8. Demonstrate different answers for different users asking the same question.
9. Provide a simple UI for testing users and permissions.
10. Design the authorization layer so it can later support ReBAC/Zanzibar-style relationships.

### Secondary Goals

1. Use Kafka for asynchronous document processing.
2. Use Redis for caching where useful.
3. Provide basic observability around retrieval and authorization decisions.
4. Make the system multi-user and tenant-ready.

---

# 5. Non-Goals

The MVP will not attempt to build:

* A complete enterprise identity provider.
* A full Google Drive/Slack/Notion integration ecosystem.
* A production-grade Zanzibar implementation.
* Fine-grained authorization at every word/token level.
* Autonomous agents with unrestricted tool access.
* Complex document editing or collaboration features.
* Enterprise compliance certifications.

These can be added later.

---

# 6. Target Users

### Admin

Manages documents, users, and permissions.

### Employee / End User

Asks questions against documents they are authorized to access.

### Developer / Security Engineer

Uses the system to understand and validate permissions-aware RAG behavior.

---

# 7. Core User Stories

### Document Management

**As an admin**, I want to upload a document so that it becomes searchable.

**As an admin**, I want to assign users access to documents so that sensitive information remains protected.

### Querying

**As a user**, I want to ask questions in natural language and receive answers based only on documents I can access.

**As a user**, I want the system to avoid exposing information from documents I do not have permission to access.

### Authorization

**As an admin**, I want to assign roles such as viewer, editor, and owner.

**As a security engineer**, I want authorization to happen before content is sent to the LLM.

### Demonstration

**As a developer**, I want Alice and Bob to ask the same question and receive different answers based on their permissions.

---

# 8. Functional Requirements

## 8.1 Authentication

The system should identify the current user before processing a query.

MVP:

```text
User
├── id
├── name
└── role
```

Authentication can initially be simplified to login/select-user functionality for demonstration purposes.

---

## 8.2 Document Upload

Admin users can upload supported documents.

Initial supported formats:

* PDF
* TXT
* Markdown
* DOCX

For each document, store:

```text
Document
├── id
├── name
├── owner_id
├── tenant_id
├── created_at
└── metadata
```

---

## 8.3 Document Ingestion

Uploaded documents are processed asynchronously.

Pipeline:

```text
Upload
   ↓
Kafka Event
   ↓
Ingestion Worker
   ↓
Text Extraction
   ↓
Chunking
   ↓
Embedding Generation
   ↓
pgvector
```

Each chunk should retain its source document identity.

```text
Chunk
├── id
├── document_id
├── content
├── embedding
└── metadata
```

---

# 9. Chunking Requirements

Documents should be split into semantically meaningful chunks.

Initial configuration:

```text
Chunk size: ~500-1000 tokens
Overlap: ~50-150 tokens
```

The exact values should be configurable.

Chunk metadata should include:

```text
document_id
chunk_id
page_number
section
tenant_id
```

---

# 10. Embedding Requirements

Generate embeddings using:

```text
text-embedding-3-small
```

or an equivalent embedding model.

Each chunk receives a vector representation.

The query should also be embedded using the same embedding model before vector search.

---

# 11. Vector Search

The MVP will use **PostgreSQL + pgvector**.

Example conceptual query:

```text
SELECT *
FROM document_chunks
WHERE document_id IN (
    documents_user_can_access
)
ORDER BY embedding <-> query_embedding
LIMIT 10;
```

The important requirement is that authorization is incorporated into the retrieval process rather than retrieving arbitrary documents first and trusting the LLM to ignore them.

---

# 12. Permission Model

## MVP Permission Model

Use a relational permission table:

```text
permissions
------------------------------------------------
user_id | document_id | permission
alice   | doc_123     | viewer
alice   | doc_456     | editor
bob     | doc_456     | viewer
```

Supported permissions:

```text
VIEWER
EDITOR
OWNER
```

Only users with appropriate read access should be able to retrieve a document.

---

# 13. Authorization Architecture

The permission layer should expose a simple interface:

```text
checkPermission(userId, documentId, permission)
```

Example:

```text
checkPermission(
    "alice",
    "q3-financials",
    "viewer"
)
→ true
```

Later, this interface can be backed by a ReBAC engine without changing the RAG query layer.

---

# 14. Future ReBAC Model

As the system evolves, permissions can become relationship-based.

Instead of:

```text
Alice → viewer → Q3 Financials
```

the model can support:

```text
Alice → member → Finance

Finance → viewer → Q3 Financials
```

Potential future relationships:

```text
user → member → group
group → viewer → document
user → manager → user
project → editor → document
owner → admin → resource
```

A Zanzibar-style authorization engine such as OpenFGA or SpiceDB can eventually replace the relational implementation.

The RAG layer should not need to change.

---

# 15. Query Pipeline

The core query flow is:

```text
User
 ↓
Authenticate
 ↓
Receive Question
 ↓
Generate Query Embedding
 ↓
Determine Authorized Documents
 ↓
Permission-Aware Vector Search
 ↓
Retrieve Top-K Authorized Chunks
 ↓
Optional Authorization Recheck
 ↓
Construct Prompt
 ↓
LLM
 ↓
Answer + Sources
```

### Critical Security Rule

**Unauthorized content must never be included in the LLM prompt.**

This protects against the model accidentally revealing restricted information.

---

# 16. Pre-Filtering vs Post-Filtering

The architecture should support both approaches.

### Preferred: Pre-Filtering

First determine authorized documents:

```text
Alice
 ↓
[doc1, doc4, doc9]
 ↓
Vector Search
 ↓
Top-K from authorized documents
```

This improves both security and retrieval quality.

### Defense in Depth: Post-Filtering

After vector retrieval, permission checks can be performed again:

```text
Vector Results
 ↓
Permission Validation
 ↓
Authorized Results
 ↓
LLM
```

The MVP should preferably use pre-filtering and retain post-filtering as an optional second safety layer.

---

# 17. LLM Generation

The LLM should receive:

```text
System Instructions
+
User Question
+
Authorized Retrieved Context
```

The system should explicitly instruct the model to answer only from the provided context.

Example:

```text
You are an enterprise assistant.

Answer using only the authorized context provided below.
Do not infer or disclose information that is not present
in the authorized context.
```

---

# 18. Source Citations

The response should optionally include source documents.

Example:

```text
Answer:
Our Q3 revenue was $42M.

Sources:
- Q3 Financial Report
- Finance Summary
```

Users should only see sources they are authorized to access.

---

# 19. UI Requirements

The MVP UI should contain:

### User Selection

```text
Current User:
[ Alice ▼ ]
```

### Chat

```text
Ask a question...

"What was our Q3 revenue?"
```

### Answer

Display:

* Generated answer
* Retrieved sources
* User identity
* Optionally, authorization decisions for demo/debug mode

### Admin Panel

Provide:

```text
Documents
Users
Permissions
```

Example:

```text
Document: Q3 Financials

Alice   Viewer ✓
Bob     No Access ✗
Charlie Owner  ✓
```

---

# 20. Demonstration Scenario

The primary product demo should show:

### Setup

```text
Q3 Financials
  Alice → viewer
  Bob   → no access

Engineering Roadmap
  Alice → no access
  Bob   → viewer
```

### Query

Both users ask:

```text
"What were the company's Q3 results?"
```

### Alice

```text
Vector Search
→ Q3 Financials
→ Permission Check = ALLOW
→ LLM receives financial context
→ Detailed answer
```

### Bob

```text
Vector Search
→ Q3 Financials candidate
→ Permission Check = DENY / excluded
→ LLM never receives financial context
→ Cannot answer using restricted information
```

This demonstrates the product's core value immediately.

---

# 21. Kafka Requirements

Kafka will decouple document uploads from ingestion.

Event:

```json
{
  "event": "DOCUMENT_UPLOADED",
  "documentId": "doc_123",
  "tenantId": "tenant_1"
}
```

Consumer workflow:

```text
Kafka
 ↓
Ingestion Worker
 ↓
Extract
 ↓
Chunk
 ↓
Embed
 ↓
Persist
```

Benefits:

* Asynchronous processing
* Retry capability
* Horizontal scalability
* Decoupled ingestion
* Better handling of large documents

Kafka is not required for the simplest MVP but should be included once the basic synchronous pipeline works.

---

# 22. Redis Requirements

Redis can be used for:

```text
Permission Cache
Query Cache
Session Cache
Embedding Cache
```

Example:

```text
permissions:alice
→ [doc1, doc5, doc8]
```

When permissions change, the cache should be invalidated.

Redis should not become the source of truth for authorization. PostgreSQL or the future authorization service remains authoritative.

---

# 23. High-Level Architecture

```text
                         ┌───────────────┐
                         │   Frontend    │
                         └───────┬───────┘
                                 │
                                 ▼
                         ┌───────────────┐
                         │   API Layer   │
                         └───────┬───────┘
                                 │
                  ┌──────────────┼───────────────┐
                  │              │               │
                  ▼              ▼               ▼
             Auth Service   Query Service   Document Service
                                 │               │
                  ┌──────────────┤               ▼
                  │              │             Kafka
                  ▼              ▼               │
              Redis         Permission           ▼
                               Service       Ingestion Worker
                  │              │               │
                  └──────┬───────┘               ▼
                         │                    Embeddings
                         │                       │
                         ▼                       ▼
                    PostgreSQL + pgvector
                         │
                         ▼
                    Authorized Context
                         │
                         ▼
                        LLM
```

---

# 24. Data Model

### Users

```text
users
----------------
id
name
email
tenant_id
created_at
```

### Documents

```text
documents
----------------
id
name
owner_id
tenant_id
storage_path
created_at
```

### Chunks

```text
document_chunks
----------------
id
document_id
content
embedding
page_number
metadata
created_at
```

### Permissions

```text
permissions
----------------
id
user_id
document_id
permission
created_at
```

---

# 25. APIs

### Upload Document

```http
POST /api/documents
```

### List Documents

```http
GET /api/documents
```

Only documents the user can access should be returned unless the requester is an admin.

### Grant Permission

```http
POST /api/documents/{documentId}/permissions
```

Request:

```json
{
  "userId": "alice",
  "permission": "VIEWER"
}
```

### Ask Question

```http
POST /api/query
```

Request:

```json
{
  "question": "What was our Q3 revenue?"
}
```

Response:

```json
{
  "answer": "Our Q3 revenue was $42M.",
  "sources": [
    {
      "documentId": "doc_123",
      "documentName": "Q3 Financials"
    }
  ]
}
```

---

# 26. Security Requirements

Security is the primary differentiator of this product.

### Requirement 1

Unauthorized documents must not be passed to the LLM.

### Requirement 2

Users must not be able to bypass authorization by modifying document IDs or query parameters.

### Requirement 3

Source citations must follow the same authorization rules as retrieved chunks.

### Requirement 4

Permission checks must happen server-side.

### Requirement 5

The LLM must not be treated as a security boundary.

### Requirement 6

Cached responses must also respect user and tenant boundaries.

### Requirement 7

Permission changes must invalidate or bypass stale authorization caches.

---

# 27. Security Test Cases

The system should include tests such as:

```text
Alice has access to doc1
→ doc1 can be retrieved

Alice does not have access to doc2
→ doc2 cannot be retrieved

Bob asks a question strongly related to doc2
→ doc2 content never reaches LLM

Permission removed
→ previously accessible document becomes inaccessible

User changes document ID manually
→ authorization still blocks access

Cached result belongs to Alice
→ Bob cannot receive Alice's restricted answer
```

A particularly important test is:

> **Can a user extract information from an unauthorized document through indirect questioning?**

---

# 28. Observability

Every query should produce structured logs containing:

```text
request_id
user_id
query
candidate_documents
authorized_documents
retrieved_chunks
filtered_chunks
latency
LLM latency
```

Do not log sensitive document content unnecessarily.

A useful debug view could show:

```text
Query
 ↓
10 vector candidates
 ↓
6 authorized
 ↓
4 selected chunks
 ↓
LLM
```

This makes the security behavior easy to understand during demonstrations.

---

# 29. Non-Functional Requirements

### Security

Authorization correctness is more important than retrieval recall.

### Performance

Target initial query latency:

```text
< 3 seconds
```

excluding unusually slow external LLM/API responses.

### Scalability

The architecture should allow:

* Horizontal query service scaling
* Multiple ingestion workers
* Kafka-based ingestion
* Vector database scaling
* Redis caching

### Availability

The MVP can tolerate occasional ingestion delays, but existing documents should remain queryable.

---

# 30. Technology Stack

### Frontend

```text
Next.js / React
TypeScript
Tailwind CSS
```

### Backend

Choose one:

```text
Spring Boot
```

or:

```text
FastAPI
```

For a backend-heavy system design project, Spring Boot is a strong choice.

### Storage

```text
PostgreSQL
pgvector
```

### Messaging

```text
Kafka
```

### Cache

```text
Redis
```

### Embeddings

```text
OpenAI text-embedding-3-small
```

### LLM

```text
OpenAI GPT model
```

### Future Authorization

```text
OpenFGA / SpiceDB
```

---

# 31. Development Phases

## Phase 1: Basic RAG

Build:

```text
Upload
→ Extract
→ Chunk
→ Embed
→ pgvector
→ Search
→ LLM
```

Goal: working RAG without permissions.

## Phase 2: Authorization

Add:

```text
Users
Documents
Permissions
```

Then modify vector search to filter by accessible documents.

## Phase 3: Secure Demo

Add UI supporting multiple users and demonstrate:

```text
Same question
→ Different permissions
→ Different retrieved context
→ Different answers
```

## Phase 4: Kafka + Redis

Move ingestion to Kafka and add Redis for appropriate caching.

## Phase 5: ReBAC

Introduce relationships:

```text
User → Group
Group → Document
User → Project
Project → Document
```

Replace the simple permission lookup with a Zanzibar-style authorization interface.

---

# 32. MVP Definition

The MVP is complete when the system can:

```text
✓ Upload documents
✓ Chunk documents
✓ Generate embeddings
✓ Store vectors
✓ Create users
✓ Assign document permissions
✓ Query documents
✓ Filter retrieval based on permissions
✓ Send only authorized chunks to LLM
✓ Return source citations
✓ Demonstrate different answers for different users
```

Kafka, Redis, and ReBAC are **evolutionary extensions**, not prerequisites for proving the core concept.

---

# 33. Success Metrics

### Security

**100% of unauthorized documents must be excluded from LLM context in authorization tests.**

### Retrieval

Measure:

```text
Recall@K
Precision@K
```

for authorized documents.

### Performance

Measure:

```text
P50 query latency
P95 query latency
Permission-check latency
Vector-search latency
LLM latency
```

### Product Demo

The primary success criterion is:

> Alice and Bob ask the same question, and the system demonstrably provides different information based on their access permissions.

---

# 34. Future Enhancements

Future versions can support:

```text
Google Drive
Slack
Notion
Jira
Confluence
SharePoint
```

with source-system permissions synchronized into a centralized authorization layer.

The target architecture becomes:

```text
                   ┌── Google Drive ACL
                   ├── Slack ACL
                   ├── Notion ACL
                   ├── Jira ACL
                   └── SharePoint ACL
                           │
                           ▼
                    Authorization Layer
                           │
                           ▼
                       Secure RAG
```

This moves the product toward the larger enterprise problem:

> **Build one AI search interface over organizational data while preserving the authorization semantics of every underlying system.**

---

# 35. One-Line Product Definition

**A RAG platform that retrieves only information the current user is authorized to see, ensuring the LLM can never answer from restricted enterprise data.**
