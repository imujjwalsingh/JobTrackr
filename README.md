# JobTrackr

**Job application tracker + AI resume matcher.** Track every application on a Kanban board, import job
descriptions, see how well your LaTeX resume matches each one (pgvector embeddings), and get bullet rewrites
from an LLM that are checked by a deterministic anti-hallucination guard before you accept them.

![Match report](docs/images/match-report.png)

## Features

- **Tracker:** Kanban board (Wishlist → Applied → Assessment → Interviewing → Offer / Rejected / Ghosted)
  with an enforced stage state machine, full stage history, salary/referral/notes, optimistic locking.
- **JD import:** paste text or a URL (SSRF-safe fetch). The LLM extracts required and nice-to-have skills,
  responsibilities and years of experience, asynchronously via Kafka.
- **Resume matcher:** upload a `.tex` resume, which is parsed into bullets, skills lines and entries and embedded
  into pgvector. Each match report gives an overall score, a skills / experience / ATS-keyword breakdown, **missing**
  skills, **undersold** skills (listed but never shown in a bullet), and per-requirement evidence.
- **Guarded rewrites:** only the weakest bullets go to the LLM. Any rewrite that adds a technology not in your
  resume, or a number not in the original bullet, is **blocked**. Accepted rewrites become a new immutable resume
  version, spliced into your LaTeX, downloadable and linked to the application.
- **Insights:** response and callback rate by source, callbacks per resume version, most-demanded skills, funnel.
- **Follow-up reminders:** applications waiting 7+ days are flagged, and one email nudge is sent per wait.

| Board | Application | Insights |
|---|---|---|
| ![Board](docs/images/board.png) | ![Application](docs/images/application.png) | ![Insights](docs/images/insights.png) |

## Architecture

A **modular monolith** (Spring Boot 4.2, Java 21) with module boundaries enforced by ArchUnit. Slow AI work
runs asynchronously: transactional outbox → Kafka → idempotent workers.

```mermaid
flowchart LR
    SPA[React SPA] --> NGINX[nginx] --> APP[Spring Boot<br/>auth · tracker · jd · resume · matcher · insights · notification]
    APP --> PG[(PostgreSQL 16 + pgvector)]
    APP --> R[(Redis)]
    APP -- outbox relay --> K[[Kafka]] -- workers --> APP
    APP --> LLM[Claude / OpenAI via Spring AI]
    APP --> EMB[local ONNX MiniLM embeddings]
```

- **[docs/HLD.md](docs/HLD.md):** goals, architecture, flows (sequence diagrams), technology choices and ADRs.
- **[docs/LLD.md](docs/LLD.md):** packages, ER diagram, state machine, API, error codes, algorithms (scoring,
  guard, LaTeX splicing), outbox/Kafka, Redis keys, testing strategy.
- **[docs/DEPLOYMENT.md](docs/DEPLOYMENT.md):** AWS target (ECS Fargate, RDS + pgvector, ElastiCache, MSK).

## Tech stack

| Area | Tech |
|---|---|
| Backend | Java 21 (virtual threads), Spring Boot 4.2, Spring Web MVC, Spring Data JPA (Hibernate 7), Bean Validation |
| Security | Spring Security 7 resource server (JWT HS256), rotating refresh tokens in HttpOnly cookies |
| Data | PostgreSQL 16 + pgvector, Flyway, Redis |
| Messaging | Kafka (KRaft) with a transactional outbox, retries and dead-letter topics |
| AI | Spring AI 2.1: Anthropic Claude (default `claude-opus-5-5`) or OpenAI for chat; local ONNX all-MiniLM-L6-v2 or OpenAI for embeddings |
| Frontend | React 19, TypeScript, Vite, TanStack Query, React Router, Tailwind CSS |
| Testing | JUnit 5, Mockito, AssertJ, Testcontainers (pgvector, Kafka, Redis), Awaitility, ArchUnit |
| Ops | Docker (multi-stage, layered), docker-compose, GitHub Actions, springdoc-openapi, Actuator |

## Quick start

Prerequisites: **Java 21**, **Docker**, **Node 22+**.

```bash
# 1. Infrastructure: Postgres+pgvector, Redis, Kafka, Mailpit
docker compose up -d

# 2. Backend on :8080 (local profile has dev defaults; first start downloads the ~90 MB embedding model)
cd backend && ./mvnw spring-boot:run

# 3. Frontend on :5173 (proxies /api to :8080)
cd frontend && npm install && npm run dev
```

Open http://localhost:5173 and register. Then upload [`frontend/public/sample-resume.tex`](frontend/public/sample-resume.tex),
create an application, paste a job description, pick the resume version and click **Analyse match**.

**Everything in containers:**

```bash
cp .env.example .env              # set JWT_SECRET (32+ random bytes)
docker compose --profile app up -d --build
# UI: http://localhost:3000   API: http://localhost:8080   Mail: http://localhost:8025
```

### Enabling the LLM (bullet rewrites)

The app runs fully **without any API key**: rule-based JD extraction and local embeddings. To get LLM extraction and
rewrite suggestions, set:

```bash
JOBTRACKR_CHAT_PROVIDER=anthropic   # or openai
ANTHROPIC_API_KEY=...               # (or OPENAI_API_KEY)
ANTHROPIC_MODEL=claude-opus-5-5     # optional override
```

Providers are selected purely by configuration. The domain code depends on our own `LlmClient` and `EmbeddingClient`
ports, not on a vendor SDK.

### Useful URLs (local)

| What | URL |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Health | http://localhost:8080/actuator/health |
| Mailpit (reminder emails) | http://localhost:8025 |

## Tests

```bash
cd backend
./mvnw test      # unit tests: domain rules, scoring, guard, LaTeX parser, SSRF guard, ArchUnit
./mvnw verify    # + integration tests on real Postgres/pgvector, Kafka and Redis (Testcontainers; needs Docker)
```

The integration tests drive the real asynchronous path (REST → outbox → Kafka → worker → pgvector) and use a
scripted LLM that deliberately invents a technology and a metric, to prove the hallucination guard blocks them.
CI runs both suites, the frontend build and both Docker builds on every push.

## Project structure

```
JobTrackr/
├── backend/            Spring Boot app (modules under com.jobtrackr.*), Flyway migrations V1-V6, Dockerfile
├── frontend/           React SPA, nginx config, Dockerfile
├── docs/               HLD, LLD, deployment guide, screenshots
├── docker-compose.yml  local infrastructure (+ "app" profile for the full stack)
└── .github/workflows/  CI
```

## Design decisions worth knowing

A few choices that are easy to get wrong. Each is explained in more depth in the docs.

- **Transactional outbox** instead of sending to Kafka from the service: no lost or phantom events (LLD §7).
- **No DB transaction around LLM or HTTP calls:** workers claim, work, then store in short transactions (LLD §7).
- **Refresh-token rotation with reuse detection**, and why `AuthService.refresh` must *not* be `@Transactional` (LLD §6).
- **404 instead of 403** for other users' resources, so ids can't be probed (HLD §6).
- **Exact pgvector search with LATERAL joins** and why there is no HNSW index (LLD §10).
- **"Undersold" skills:** a skill listed in the skills section but used in no bullet (LLD §10).
- **The guard is deterministic code, not a prompt instruction** (LLD §10).
- **LaTeX span splicing** keeps the user's formatting byte-for-byte (LLD §9).
- **Advisory lock + unique key** make the reminder job safe with many instances (LLD §12).
