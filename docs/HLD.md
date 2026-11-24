# JobTrackr: High-Level Design

## 1. Problem and goals

During a job switch you apply to 30-100 companies. Status, follow-ups and "which resume did I send where"
get lost, and one generic resume gets filtered out by ATS keyword checks.

JobTrackr is a single-user-per-account web app that:

1. **Tracks applications** on a Kanban board with an enforced stage pipeline and a full history.
2. **Imports job descriptions** (pasted text or URL) and extracts skills and responsibilities.
3. **Matches a resume against a JD** using embeddings (pgvector): an overall score, missing and *undersold*
   skills, and the weakest bullets.
4. **Suggests bullet rewrites** with an LLM, behind a deterministic **anti-hallucination guard**, and turns
   accepted suggestions into a new, immutable resume version exported back to LaTeX.
5. **Reports insights**: response/callback rate by source, callbacks per resume version, most-demanded
   skills, and the stage funnel.
6. **Nudges follow-ups** by email when an application sits in APPLIED for a week.

**Non-goals (for now):** multi-tenant teams, PDF resume editing, scraping JS-rendered job boards,
mobile apps.

## 2. Architecture overview

A **modular monolith**: one deployable Spring Boot application, split into modules with enforced
boundaries. Slow work (LLM, embeddings, page fetches) runs **asynchronously** via Kafka, fed by a
transactional outbox.

```mermaid
flowchart LR
    subgraph Client
        SPA["React SPA<br/>(Vite, TanStack Query)"]
    end
    subgraph Edge
        NGINX["nginx<br/>static files + /api proxy"]
    end
    subgraph App["Spring Boot 4.2 modular monolith (Java 21, virtual threads)"]
        direction TB
        API["REST API + Spring Security (JWT)"]
        MODS["auth · tracker · jd · resume · matcher · insights · notification"]
        AI["ai: LLM + embedding ports<br/>(Spring AI adapters)"]
        OUTBOX["Outbox relay"]
        WORKERS["Kafka consumers<br/>(jd / resume / matcher workers)"]
        API --> MODS
        MODS --> AI
        WORKERS --> MODS
    end
    PG[("PostgreSQL 16<br/>+ pgvector")]
    REDIS[("Redis<br/>cache + rate limits")]
    KAFKA[["Kafka (KRaft)"]]
    LLM["Claude (Anthropic) / OpenAI<br/>chat"]
    EMB["all-MiniLM-L6-v2 (local ONNX)<br/>or OpenAI embeddings"]
    SMTP["SMTP (Mailpit locally)"]

    SPA --> NGINX --> API
    MODS --> PG
    OUTBOX --> PG
    OUTBOX --> KAFKA --> WORKERS
    MODS --> REDIS
    AI --> LLM
    AI --> EMB
    MODS --> SMTP
```

### Why a modular monolith and not microservices

| Concern | Modular monolith (chosen) | Microservices |
|---|---|---|
| Team size | One developer | Pays off with several teams |
| Consistency | Local ACID transactions (e.g. "create tailored version + link to application" is one transaction) | Sagas, eventual consistency everywhere |
| Ops cost | One app, one DB | N deploy pipelines, service discovery, distributed tracing |
| Boundaries | Enforced by ArchUnit in the build | Enforced by the network |

The boundaries are real (modules talk only through `service` / `web.dto`, reference each other by id, own
their tables), so a module can be extracted later. The first candidate is the **matcher worker**: it's
CPU/IO heavy, already event-driven, and scales independently.

## 3. Modules

| Module | Responsibility | Owns tables |
|---|---|---|
| `auth` | Register, login, JWT access tokens, rotating refresh tokens | `users`, `refresh_tokens` |
| `tracker` | Applications, stage state machine, stage history, board | `job_applications`, `stage_history` |
| `jd` | JD import (text or URL), SSRF-safe fetch, LLM extraction, requirement embeddings | `job_descriptions`, `jd_requirements` |
| `resume` | LaTeX upload and parsing into chunks, immutable versions, embedding, export | `resumes`, `resume_versions`, `resume_chunks` |
| `matcher` | pgvector similarity, scoring, rewrite suggestions, hallucination guard, tailored versions | `match_reports`, `rewrite_suggestions` |
| `insights` | Read-only aggregate queries for the dashboard | none (reads others) |
| `notification` | Follow-up detection, daily reminder emails | `follow_up_reminders` |
| `ai` (shared) | `LlmClient` / `EmbeddingClient` ports, Spring AI adapters, caches, skill lexicon | none |
| `common` (shared) | Errors (RFC 9457), outbox and Kafka, rate limiting, auditing, request ids | `outbox_events` |

Dependency direction (acyclic, checked by ArchUnit):
`matcher → tracker → {jd, resume}`, `notification → {tracker, auth}`, `{jd, resume, matcher} → ai`,
everything → `common`.

## 4. Key flows

### 4.1 JD import (async)

```mermaid
sequenceDiagram
    actor U as User
    participant API as JobDescriptionController
    participant S as JobDescriptionService
    participant DB as Postgres
    participant R as OutboxRelay
    participant K as Kafka
    participant W as JD worker
    participant L as LlmClient
    participant E as EmbeddingClient

    U->>API: POST /job-descriptions {text | url}
    API->>S: validate (URL syntax / SSRF pre-check)
    S->>DB: INSERT job_descriptions (PENDING) + INSERT outbox_events (same tx)
    API-->>U: 202 Accepted {id, status: PENDING}
    R->>DB: SELECT ... FOR UPDATE SKIP LOCKED
    R->>K: send jobtrackr.jd.imported
    K->>W: deliver (key = jd id)
    W->>DB: claim (PENDING → PROCESSING)
    W->>W: fetch page (SSRF guard) if URL
    W->>L: extract skills/responsibilities (no DB tx open)
    W->>E: embed requirements
    W->>DB: insert requirements + vectors, READY (short tx)
    U->>API: GET /job-descriptions/{id} (poll) → READY
```

### 4.2 Match, rewrite, tailor

```mermaid
sequenceDiagram
    actor U as User
    participant M as MatchService
    participant W as Matcher worker
    participant PG as Postgres/pgvector
    participant L as LLM
    participant G as HallucinationGuard
    participant RS as ResumeService
    participant T as JobApplicationService

    U->>M: POST /match-reports {jdId, versionId, applicationId}
    M->>M: check JD READY + version READY + ownership
    M-->>U: 202 {reportId}
    Note over M,W: outbox → Kafka (jobtrackr.match.requested)
    W->>PG: LATERAL join: nearest chunk + nearest bullet per requirement (<=>)
    W->>W: score skills / experience / keywords, find missing + undersold
    W->>L: rewrite ONLY the weakest bullets (+ their target requirements)
    L-->>W: rewrites
    W->>G: check every rewrite (new tech? new numbers? length?)
    W->>PG: suggestions PENDING / BLOCKED, report DONE
    U->>M: PATCH suggestion ACCEPTED (repeat)
    U->>M: POST /match-reports/{id}/tailored-version
    M->>RS: splice accepted text into LaTeX → new version v(n+1)
    M->>T: link version to application
    Note over M,T: one local transaction across 3 modules
```

### 4.3 Session (JWT + refresh rotation)

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as /api/v1/auth
    B->>A: POST /login
    A-->>B: 200 {accessToken (15 min)} + Set-Cookie refresh (HttpOnly, SameSite=Strict, Path=/api/v1/auth)
    B->>B: keep access token in memory only
    Note over B: … 15 min later an API call returns 401
    B->>A: POST /refresh (cookie)
    A->>A: revoke old token, issue new one in same family
    A-->>B: new access token + rotated cookie
    Note over A: replaying an already-rotated token ⇒ whole family revoked (theft signal)
```

## 5. Data and infrastructure choices

| Need | Choice | Why |
|---|---|---|
| System of record | PostgreSQL 16 | Relational data, transactions, JSONB for immutable report details |
| Vector search | **pgvector** in the same Postgres | Vectors live next to the rows they describe; one backup, one transaction; exact search is fast for per-resume candidate sets. A dedicated vector DB adds ops for no benefit at this scale |
| Schema changes | Flyway | Versioned, reviewable SQL; `ddl-auto=validate` catches drift |
| Async work | Kafka (KRaft) + transactional outbox | Decouples slow AI calls from requests; outbox avoids dual writes; replayable; DLT for poison messages |
| Cache / limits | Redis | Embedding + LLM response cache (cost), per-user AI rate limits, per-IP login limits |
| LLM | Spring AI, provider by property (Claude via the official Anthropic SDK, or OpenAI) | Swappable without code changes; falls back to rule-based extraction with no key |
| Embeddings | Local ONNX all-MiniLM-L6-v2 (384-d) by default; OpenAI optional | Free and offline; hashing fallback for tests |
| Email | Spring Mail → SMTP | Mailpit catches mail locally |

## 6. Cross-cutting concerns

**Security**
- Stateless JWT (HS256) via Spring Security's resource server; no hand-written filter.
- Refresh tokens: random 256-bit, stored hashed, rotated, reuse-detected, HttpOnly + SameSite=Strict cookie.
- Every query is owner-scoped; another user's id returns **404** (no IDOR, no existence leak).
- **SSRF**-safe URL fetching (scheme/port allow-list, public-IP check on every redirect hop, size and time limits).
- **Prompt-injection** hygiene: user text only as delimited template parameters; the system prompt treats it as data.
- **Hallucination guard** on every LLM rewrite (deterministic, not prompt-based).
- Rate limits: AI endpoints per user, login/register per IP (Redis, atomic Lua).
- Secrets only from environment variables; the prod profile has no fallbacks.

**Reliability**
- Outbox gives at-least-once delivery; consumers are idempotent (status claims, delete-then-insert results).
- Retries then dead-letter topics; business failures become `FAILED` with a user-facing reason.
- Slow remote calls never hold a DB transaction or connection.
- Optimistic locking on applications (JPA `@Version` + version echoed by the client over HTTP).
- Scheduled jobs are safe with N instances (advisory lock, `SKIP LOCKED`).
- Redis is optional at runtime: cache and rate limiter fail open.

**Observability**
- `X-Request-Id` correlation id in logs (MDC) and in every error body.
- Actuator health with liveness/readiness probes; ECS-format structured JSON logs in prod.

**Performance**
- Java 21 virtual threads for request handling.
- Embedding and LLM caches keyed by content hash.
- Exact pgvector search over small candidate sets (no ANN index needed); LATERAL join in one round trip.

## 7. Deployment view

- **Local:** `docker compose up -d` (Postgres+pgvector, Redis, Kafka, Mailpit), app from the IDE, Vite dev
  server with an `/api` proxy. Or `docker compose --profile app up` for everything in containers.
- **CI:** GitHub Actions runs unit tests, Testcontainers integration tests and the frontend build, and builds
  both images.
- **Cloud target (AWS):** see [DEPLOYMENT.md](DEPLOYMENT.md): ECS Fargate behind an ALB, RDS PostgreSQL
  (pgvector), ElastiCache Redis, MSK Serverless, Secrets Manager.

## 8. Key decisions (ADR summary)

| # | Decision | Alternatives considered | Reason |
|---|---|---|---|
| 1 | Modular monolith | Microservices | One dev; local transactions; extraction path kept open |
| 2 | Spring Boot 4.2 / Spring AI 2.1 | Boot 3.5 / Spring AI 1.1 | Current generation; Spring AI 2.x builds on the official Anthropic SDK |
| 3 | Resource-server JWT | jjwt + custom `OncePerRequestFilter` | Less custom security code |
| 4 | Refresh token in HttpOnly cookie, access token in memory | Both in localStorage | XSS can't steal a long-lived credential |
| 5 | Transactional outbox | `@TransactionalEventListener` → Kafka, or direct send | No lost or phantom events |
| 6 | pgvector in Postgres | Pinecone / Qdrant / Elasticsearch | Same DB and transaction; scale doesn't need ANN |
| 7 | Our own AI ports over Spring AI | Spring AI types everywhere | Testability, offline fallbacks, provider swap |
| 8 | Deterministic guard + human accept/reject | Trust the prompt | Prompts are requests, not guarantees |
| 9 | LaTeX span splicing for export | Regenerate the document | Byte-for-byte preservation of the user's formatting |
| 10 | Read-side SQL for insights | Entity loading + Java aggregation | Correct, fast, simple; insights owns no data |

## 9. Evolution

1. Extract the **matcher worker** as its own service (it already communicates through Kafka); give it a copy of
   the vectors fed by events instead of the cross-module similarity query.
2. Add PDF import (text extraction to chunks; export as Markdown/DOCX instead of LaTeX).
3. Per-user follow-up preferences and digest emails.
4. Evaluate rewrite quality with an offline eval set before changing prompts or models.
