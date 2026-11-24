# JobTrackr: Low-Level Design

Companion to [HLD.md](HLD.md). Each section points at the classes that implement it.

## 1. Package structure

```
com.jobtrackr
├── JobTrackrApplication
├── common/                         shared infrastructure (no feature logic)
│   ├── config/                     Clock + JPA auditing, OpenAPI, MVC (resolvers, interceptors)
│   ├── error/                      ApiException hierarchy, GlobalExceptionHandler, ProblemDetails
│   ├── events/                     EventPublisher, OutboxEvent(+Repository), OutboxRelay, KafkaConfig, Topics
│   ├── persistence/                BaseEntity (UUIDv7 + createdAt), AuditableEntity (+updatedAt), PgVector
│   ├── ratelimit/                  @RateLimited, RateLimitInterceptor, RedisRateLimiter (Lua)
│   ├── security/                   @CurrentUserId + resolver
│   └── web/                        RequestIdFilter, PageResponse
├── ai/                             shared AI layer
│   ├── AiConfig, AiProperties      picks implementations from Spring AI auto-configuration
│   ├── embedding/                  EmbeddingClient (port), SpringAi-, Caching-, HashingEmbeddingClient
│   ├── llm/                        LlmClient (port), SpringAiLlmClient, RuleBasedLlmClient, Prompts, LlmResponseCache
│   └── skills/                     SkillLexicon (+ resources/skills/skill-lexicon.txt)
├── auth/        domain · repository · security · service · web(+dto)
├── tracker/     domain · repository · service · web(+dto)
├── jd/          domain · repository · fetch · service · messaging · web(+dto)
├── resume/      domain · repository · latex · service · messaging · web(+dto)
├── matcher/     domain · repository · scoring · guard · service · messaging · web(+dto)
├── insights/    repository · service · web(+dto)
└── notification/ domain · repository · email · service · web(+dto)
```

**Module rules** (`ArchitectureTest`):
- A module uses another module only through `<module>.service` and `<module>.web.dto`.
- `common` and `ai` never depend on feature modules.
- No cycles between top-level packages.
- Controllers never touch repositories.

Cross-module data is passed as plain records (`ApplicationSnapshot`, `JobDescriptionView`,
`ResumeVersionView`) that use only JDK types, never another module's entities or enums.

## 2. Data model

```mermaid
erDiagram
    users ||--o{ refresh_tokens : has
    users ||--o{ job_applications : tracks
    users ||--o{ job_descriptions : imports
    users ||--o{ resumes : owns
    job_applications ||--o{ stage_history : "audit trail"
    job_applications }o--o| job_descriptions : "targets"
    job_applications }o--o| resume_versions : "sent with"
    job_descriptions ||--o{ jd_requirements : "extracted into"
    resumes ||--o{ resume_versions : "immutable versions"
    resume_versions ||--o{ resume_chunks : "parsed into"
    resume_versions |o--o{ resume_versions : "parent of"
    match_reports }o--|| job_descriptions : compares
    match_reports }o--|| resume_versions : against
    match_reports }o--o| job_applications : "for"
    match_reports ||--o{ rewrite_suggestions : proposes
    rewrite_suggestions }o--|| resume_chunks : rewrites
    job_applications ||--o{ follow_up_reminders : nudged

    users { uuid id PK
        varchar email UK
        varchar password_hash
        varchar name }
    refresh_tokens { uuid id PK
        uuid user_id FK
        uuid family_id
        varchar token_hash UK
        timestamptz expires_at
        timestamptz revoked_at }
    job_applications { uuid id PK
        uuid user_id FK
        varchar company
        varchar role
        varchar source
        varchar stage
        bigint salary_min
        bigint salary_max
        date applied_on
        uuid job_description_id FK
        uuid resume_version_id FK
        timestamptz stage_changed_at
        bigint version }
    stage_history { uuid id PK
        uuid application_id FK
        varchar from_stage
        varchar to_stage
        timestamptz changed_at }
    job_descriptions { uuid id PK
        uuid user_id FK
        varchar source_url
        text raw_text
        varchar status
        jsonb extraction_json }
    jd_requirements { uuid id PK
        uuid job_description_id FK
        varchar category
        varchar priority
        varchar text
        varchar skill
        vector_384 embedding }
    resume_versions { uuid id PK
        uuid resume_id FK
        uuid parent_version_id FK
        int version_number
        text content
        varchar status }
    resume_chunks { uuid id PK
        uuid resume_version_id FK
        varchar section
        varchar kind
        varchar text
        int source_start
        int source_end
        vector_384 embedding }
    match_reports { uuid id PK
        varchar status
        int overall_score
        jsonb details_json
        uuid tailored_version_id FK }
    rewrite_suggestions { uuid id PK
        uuid chunk_id FK
        varchar suggested_text
        varchar status
        varchar guard_reason }
```

Conventions (Flyway `V1`–`V6`):
- **UUIDv7 primary keys** (`@UuidGenerator(style = VERSION_7)`): unguessable, URL-safe and time-ordered,
  so B-tree inserts stay local.
- **Enums as `VARCHAR` + `CHECK`**, not PG `ENUM`: adding a value is a trivial migration.
- **`vector(384)` columns are not mapped in JPA.** They are written and read with `JdbcTemplate`
  (`?::vector`), which keeps the pgvector usage explicit.
- **JSONB** only for immutable, read-as-a-whole documents (`extraction_json`, `details_json`).
- Owner-scoped indexes: `(user_id, stage)`, `(user_id, created_at DESC)`; partial index on unpublished outbox rows.
- FKs use `ON DELETE CASCADE` for owned children and `SET NULL` for soft links (application → JD / version).

## 3. Stage state machine (`tracker.domain.Stage`)

```mermaid
stateDiagram-v2
    [*] --> WISHLIST
    [*] --> APPLIED : created as applied
    WISHLIST --> APPLIED
    APPLIED --> ASSESSMENT
    APPLIED --> INTERVIEWING
    APPLIED --> OFFER
    APPLIED --> REJECTED
    APPLIED --> GHOSTED
    ASSESSMENT --> INTERVIEWING
    ASSESSMENT --> REJECTED
    ASSESSMENT --> GHOSTED
    INTERVIEWING --> OFFER
    INTERVIEWING --> REJECTED
    INTERVIEWING --> GHOSTED
    GHOSTED --> ASSESSMENT : late reply
    GHOSTED --> INTERVIEWING
    GHOSTED --> REJECTED
    OFFER --> [*]
    REJECTED --> [*]
```

`JobApplication.moveTo()` validates the transition (409 `INVALID_STAGE_TRANSITION`), updates
`stage_changed_at`, sets `applied_on` on first move to APPLIED, and **returns** the `StageHistory` row, so a
stage cannot change without an audit record. Responses include `allowedNextStages`, which the UI uses for
legal drop targets.

## 4. REST API (all under `/api/v1`, JSON, Bearer JWT unless noted)

| Method | Path | Notes |
|---|---|---|
| POST | `/auth/register` | public · 201 + refresh cookie · rate-limited per IP |
| POST | `/auth/login` | public · rate-limited per IP |
| POST | `/auth/refresh` | public · uses the refresh cookie, rotates it |
| POST | `/auth/logout` | public · revokes the token family, clears the cookie |
| GET | `/users/me` | |
| GET | `/applications?stage&source&q&page&size&sort` | paged (`PageResponse`), max size 100 |
| GET | `/applications/board` | 7 columns in pipeline order |
| POST | `/applications` | 201 + Location |
| GET / PUT / DELETE | `/applications/{id}` | PUT requires the `version` read earlier (409 if stale) |
| POST | `/applications/{id}/stage` | `{stage, note}` |
| GET | `/applications/{id}/history` | |
| POST | `/job-descriptions` | `{text}` or `{url}` · **202** async · rate-limited (ai) |
| GET | `/job-descriptions`, `/job-descriptions/{id}` | poll until READY / FAILED |
| POST | `/job-descriptions/{id}/retry` | FAILED only |
| POST | `/resumes` | multipart `.tex` **or** JSON `{name, content}` · 201 |
| GET / DELETE | `/resumes`, `/resumes/{id}` | |
| GET | `/resume-versions/{id}` | with chunks |
| GET | `/resume-versions/{id}/export` | `application/x-tex` attachment |
| POST | `/match-reports` | `{jobDescriptionId, resumeVersionId, applicationId?}` · 202 · rate-limited (ai) |
| GET | `/match-reports?applicationId`, `/match-reports/{id}` | |
| PATCH | `/match-reports/{id}/suggestions/{sid}` | `{decision: ACCEPTED \| REJECTED}` |
| POST | `/match-reports/{id}/tailored-version` | 201 → new resume version |
| GET | `/insights` | dashboard payload |
| GET | `/follow-ups` | applications waiting ≥ 7 days |

OpenAPI: `/v3/api-docs`, Swagger UI: `/swagger-ui.html`.

## 5. Error model

Every error is an RFC 9457 `application/problem+json` body:

```json
{
  "type": "about:blank", "title": "Conflict", "status": 409,
  "detail": "Cannot move an application from WISHLIST to OFFER; allowed: [APPLIED]",
  "code": "INVALID_STAGE_TRANSITION",
  "requestId": "9f6c…", "timestamp": "2026-11-24T16:30:00Z"
}
```

| Code | Status | Raised by |
|---|---|---|
| `VALIDATION_FAILED` (+ `errors[]`) | 400 | Bean Validation |
| `INVALID_SALARY_RANGE`, `VERSION_REQUIRED`, `INVALID_SORT`, `JD_SOURCE_REQUIRED`, `INVALID_JD_URL`, `RESUME_HAS_NO_BULLETS`, `UNSUPPORTED_FORMAT`, `INVALID_ENCODING` | 400 | services/controllers |
| `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `INVALID_REFRESH_TOKEN` | 401 | security / auth |
| `NOT_FOUND` | 404 | any owner-scoped lookup (also for other users' ids) |
| `EMAIL_TAKEN`, `INVALID_STAGE_TRANSITION`, `CONCURRENT_MODIFICATION`, `JD_NOT_READY`, `RESUME_NOT_READY`, `SUGGESTION_BLOCKED`, `NO_ACCEPTED_SUGGESTIONS`, `REPORT_FINALIZED`, `REPORT_NOT_DONE`, `JD_NOT_FAILED` | 409 | domain rules |
| `RATE_LIMITED` (+ `Retry-After`) | 429 | `RateLimitInterceptor` |
| `INTERNAL_ERROR` | 500 | anything unexpected (logged with the request id) |

Security-layer errors (filter chain, before MVC) use the same shape via `ProblemSecurityHandlers`.

## 6. Authentication details

| Item | Value |
|---|---|
| Access token | JWT HS256, 15 min, claims `sub` = user id, `email`, `name`, `iss` = jobtrackr |
| Issue / verify | `NimbusJwtEncoder` / `NimbusJwtDecoder` with issuer validation; secret ≥ 32 bytes enforced at startup |
| Refresh token | 32 random bytes (Base64URL), 14 days, stored as SHA-256 hex |
| Cookie | `jobtrackr_refresh`, `HttpOnly`, `SameSite=Strict`, `Path=/api/v1/auth`, `Secure` in prod |
| Passwords | `DelegatingPasswordEncoder` (bcrypt), upgraded on login if parameters change; 8-72 chars |

**Rotation algorithm** (`RefreshTokenService.rotate`):
1. Look up by hash `FOR UPDATE` (serialises concurrent refreshes of the same token).
2. Already revoked → revoke the whole `family_id`, commit, return 401. `noRollbackFor` keeps the revocation,
   and `AuthService.refresh` is deliberately not `@Transactional`, because an outer transaction would roll it back.
3. Expired → 401.
4. Otherwise revoke the current token and issue a new one in the same family.

**Timing-safe login:** an unknown email is still checked against a dummy bcrypt hash, so response time
doesn't reveal which emails exist.

The client keeps the access token in memory and calls refresh on 401 with a **single-flight** promise. Parallel
refreshes would replay a rotated token and trip reuse detection.

## 7. Async processing

### Outbox (`common.events`)

```
EventPublisher.publish(topic, key, event)  @Transactional(propagation = MANDATORY)
  └─ INSERT outbox_events(topic, message_key, payload)        -- same tx as the business change

OutboxRelay.relay()  @Scheduled(fixedDelay = 1s)
  BEGIN
    SELECT * FROM outbox_events WHERE published_at IS NULL
      ORDER BY created_at LIMIT 50 FOR UPDATE SKIP LOCKED
    for each: kafka.send(topic, key, payload).get(10s) → published_at = now()
              on failure: attempts++, last_error, stop (keeps order)
  COMMIT
```

### Topics

| Topic | Key | Consumer | Work |
|---|---|---|---|
| `jobtrackr.jd.imported` | jd id | `jd-worker` | fetch → extract → embed requirements |
| `jobtrackr.resume.version-created` | version id | `resume-worker` | embed chunks → READY |
| `jobtrackr.match.requested` | report id | `matcher-worker` | similarity → score → rewrites → guard |
| `<topic>.DLT` | same | none | dead letters after 1 + 2 retries (1 s apart) |

Payloads are `EntityEvent(id, userId)`: ids only. Consumers reload state, so stale events are harmless.

### Worker template (idempotent, short transactions)

```
claim:   tx { load; if status in (DONE/READY/FAILED) → skip; status = PROCESSING }
work:    no transaction: HTTP fetch, LLM call, embeddings
store:   tx { delete previous results for this id; insert results; status = DONE/READY }
failure: tx { status = FAILED, user-facing reason }   (unexpected exceptions are logged)
```

## 8. AI layer (`ai`)

```mermaid
classDiagram
    class EmbeddingClient { <<interface>> +embed(List~String~) List~float[]~ +modelId() }
    class LlmClient { <<interface>> +name() +extractJobDescription(text) JdExtraction +supportsRewrites() +rewriteBullets(RewriteRequest) List~BulletRewrite~ }
    EmbeddingClient <|.. SpringAiEmbeddingClient
    EmbeddingClient <|.. CachingEmbeddingClient
    EmbeddingClient <|.. HashingEmbeddingClient
    CachingEmbeddingClient o-- EmbeddingClient : decorates
    LlmClient <|.. SpringAiLlmClient
    LlmClient <|.. RuleBasedLlmClient
    SpringAiLlmClient --> LlmResponseCache
    SpringAiEmbeddingClient --> EmbeddingModel : Spring AI
    SpringAiLlmClient --> ChatModel : Spring AI
```

**Provider selection** (`AiConfig`), driven only by properties:

| Property | Values | Effect |
|---|---|---|
| `spring.ai.model.chat` (`JOBTRACKR_CHAT_PROVIDER`) | `anthropic` · `openai` · `none` | `SpringAiLlmClient`, or `RuleBasedLlmClient` when `none` |
| `spring.ai.anthropic.chat.model` (`ANTHROPIC_MODEL`) | default `claude-opus-5-5` | Claude through Spring AI's Anthropic module (built on the official Anthropic Java SDK) |
| `spring.ai.model.embedding` (`JOBTRACKR_EMBEDDING_PROVIDER`) | `transformers` · `openai` · `none` | local ONNX MiniLM (384-d) / OpenAI `text-embedding-3-small` at 384 dims / hashing fallback |

**Structured output:** `ChatClient…call().entity(JdExtraction.class)`. Spring AI derives a JSON schema from
the record. Rewrites come back wrapped as `RewriteBatch{rewrites:[…]}`.

**Prompt-injection hygiene:** user text is passed only as a template parameter inside
`<job_description>` / `<rewrite_input>` tags, and the system prompt states that the content is data.

**Caching (Redis):**

| Key | Value | TTL |
|---|---|---|
| `emb:{modelId}:{sha256(text)}` | Base64 float32 vector | 30 days |
| `llm:{task}:{promptVersion}:{model}:{sha256(input)}` | JSON result | 7 days |
| `rl:{policy}:{user:<id> \| ip:<addr>}` | counter (fixed window, Lua INCR + PEXPIRE) | window |

Bumping `Prompts.VERSION` invalidates cached LLM output.

## 9. Resume parsing (`resume.latex`)

`LatexResumeParser.parse(source)`:
1. Blank comments with spaces (`LatexSource.maskComments`), keeping offsets identical to the original.
2. Parse only between `\begin{document}` and `\end{document}` (macro definitions in the preamble are ignored).
3. Sections from `\section{…}` / `\section*{…}` (also `\cvsection`, `\resumeSection`) → `ResumeSection`
   by heading keywords.
4. Chunks:
   - `\resumeItem{…}` / `\resumeSubItem{…}{…}` → **BULLET** (the last argument is the editable span).
   - `\resume…Heading{…}{…}…` → **ENTRY** (arguments joined with " | ").
   - `\item …` up to the next `\item` / `\end{` / `\begin{` / list macro → **BULLET**. Inside a SKILLS section it
     is split on `\\` into **SKILLS** lines.
   - A summary section without a list → **TEXT**.
5. `LatexText.toPlain` strips formatting commands, keeps `\href` text, unescapes `\% \& \$ \# \_`.

**Export:** a version stores the complete LaTeX. `createDerivedVersion` replaces each accepted bullet's
`[source_start, source_end)` span with `LatexText.escape(newText)`, working from the end of the file backwards
so earlier offsets stay valid. Everything else in the file is unchanged, byte for byte.

## 10. Matcher (`matcher`)

### Similarity (one query, `SimilarityRepository`)

```sql
SELECT r.id, best.id, best.similarity, best_bullet.id, best_bullet.similarity
FROM jd_requirements r
LEFT JOIN LATERAL (SELECT c.id, 1 - (c.embedding <=> r.embedding) AS similarity
                   FROM resume_chunks c WHERE c.resume_version_id = :v AND c.embedding IS NOT NULL
                   ORDER BY c.embedding <=> r.embedding LIMIT 1) best ON true
LEFT JOIN LATERAL (… same, AND c.kind = 'BULLET' …) best_bullet ON true
WHERE r.job_description_id = :jd AND r.embedding IS NOT NULL
```

`<=>` is cosine distance, so similarity = 1 − distance. The search is exact (sequential scan over one version's
chunks); an HNSW index only pays off when searching across many versions or users.

### Classification (`MatchScorer`)

| Requirement | Rule | Status |
|---|---|---|
| Skill | named (lexicon, alias-aware) in a bullet / entry / summary | MATCHED (keyword) |
| Skill | named only in a skills line | **UNDERSOLD** |
| Skill | not named, similarity ≥ strong | MATCHED (semantic) |
| Skill | otherwise | MISSING |
| Responsibility | similarity ≥ strong (0.65) | MATCHED |
| Responsibility | weak (0.35) ≤ similarity < strong | WEAK |
| Responsibility | similarity < weak | MISSING |

Thresholds come from `jobtrackr.matcher.*`, calibrated against MiniLM: paraphrases score 0.8-0.9,
related requirements 0.35-0.6.

### Scores (0-100)

```
skills     = Σ w·credit / Σ w     w: required 1.0, nice 0.5; credit: MATCHED 1, UNDERSOLD 0.6, else 0
experience = Σ w·clamp((sim − weak)/(strong − weak), 0, 1) / Σ w      over responsibilities
keywords   = |JD skills named anywhere in the resume| / |JD skills|
overall    = round(0.5·skills + 0.3·experience + 0.2·keywords)
```
An empty category scores 100 (nothing was asked).

### Rewrite selection and guard

- Candidates: for every WEAK responsibility and UNDERSOLD skill, the **nearest bullet**. Targets are grouped per
  bullet and ranked by Σ(required ? 1 : 0.5) + (1 − similarity). The top `max-rewrite-bullets` (6) are kept.
- Only those bullets, their target requirements and the resume's technology vocabulary (the allow-list) are sent
  to the LLM.
- `HallucinationGuard.check(original, suggestion, resumeText)` blocks a rewrite that:
  1. names a lexicon technology not present anywhere in the resume;
  2. contains a tech-looking token (CamelCase, ACRONYM, `S3`/`EC2`, `Node.js`) absent from the resume, except
     generic ones such as API, CRUD, JSON;
  3. contains a number/metric (`40%`, `3x`, `2M`) not in the original bullet;
  4. is empty or longer than 60 words.

  Blocked suggestions are stored as `BLOCKED` with a reason, so the guard's behaviour is visible.

## 11. Insights (`insights.repository.InsightsQueries`)

- **Response** = reached a callback stage **or** REJECTED. **Callback** = ever reached
  ASSESSMENT / INTERVIEWING / OFFER (read from `stage_history`, so a later rejection still counts).
- Per-source and per-resume-version rates use `count(*) FILTER (WHERE …)`.
- The funnel uses per-application `bool_or(...)` flags, because stages can be skipped
  ("reached X or beyond").
- Top skills: `count(DISTINCT job_description_id)` over SKILL requirements of READY JDs.
- All five queries run in one read-only transaction (a consistent snapshot).

## 12. Follow-up reminders (`notification`)

- **Due:** stage = APPLIED and `stage_changed_at < now − 7d` (`jobtrackr.notifications.follow-up.after`).
- **Job:** `@Scheduled(cron = "0 0 9 * * *")` runs inside a transaction that first calls
  `pg_try_advisory_xact_lock(7204311)`. Only one instance proceeds, and the lock is released at commit.
- **Idempotency:** unique `(application_id, stage_changed_at)` in `follow_up_reminders`. Each wait is nudged
  once; moving stages starts a new wait.
- `EmailSender`: SMTP when `JOBTRACKR_EMAIL_ENABLED=true` and a mail host is configured, otherwise logging.

## 13. Configuration reference

| Property | Default | Meaning |
|---|---|---|
| `jobtrackr.security.jwt.secret` | `JWT_SECRET` (required) | HMAC key, ≥ 32 bytes |
| `jobtrackr.security.jwt.access-token-ttl` / `refresh-token-ttl` | 15m / 14d | |
| `jobtrackr.security.refresh-cookie.secure` | true (false locally) | |
| `jobtrackr.security.cors.allowed-origins` | localhost:5173, :3000 | |
| `jobtrackr.outbox.poll-interval-ms` / `batch-size` / `retention` | 1000 / 50 / 7d | |
| `jobtrackr.ai.embedding-dimensions` | 384 | must match `vector(384)` |
| `jobtrackr.ai.jd-max-chars` | 50000 | fetched-page cap |
| `jobtrackr.matcher.strong-similarity` / `weak-similarity` / `max-rewrite-bullets` | 0.65 / 0.35 / 6 | |
| `jobtrackr.rate-limit.policies.ai` / `.login` | 30 per 1h / 10 per 5m | |
| `jobtrackr.notifications.follow-up.after` / `cron` | 7d / 09:00 daily | |

## 14. Testing strategy

| Layer | Tool | Examples |
|---|---|---|
| Pure domain / algorithms | JUnit 5 + AssertJ | `StageTest`, `JobApplicationTest`, `MatchScorerTest`, `HallucinationGuardTest`, `LatexResumeParserTest`, `SkillLexiconTest`, `SafeUrlFetcherTest` |
| Services with mocks | Mockito | `RefreshTokenServiceTest` |
| Architecture | ArchUnit | `ArchitectureTest` |
| Integration (full context) | `@SpringBootTest` + MockMvc + **Testcontainers** (pgvector, Kafka, Redis) | `AuthIT`, `JobApplicationIT`, `JobDescriptionIT`, `ResumeIT`, `MatcherIT`, `InsightsIT`, `FollowUpIT` |

- Integration tests exercise the **real async path** (outbox → Kafka → worker → pgvector) and poll with Awaitility.
- Test doubles: `ScriptedLlmConfiguration`, a deterministic LLM that returns honest rewrites, invented-tech
  rewrites and invented-metric rewrites to prove the guard end to end; `RecordingEmailSender`; hashing embeddings.
- All ITs share one Spring context, and therefore one set of containers.
- `mvn test` runs unit tests (`*Test`); `mvn verify` adds integration tests (`*IT`, Failsafe).

## 15. Known limitations

- DNS rebinding between the SSRF check and the HTTP client's own lookup is not fully closed (would need IP
  pinning or an egress proxy).
- Job boards that render with JavaScript or require login can't be fetched; pasting the text is the reliable path.
- The LaTeX parser is heuristic: exotic custom macros yield fewer chunks (never wrong spans).
- Rewritten bullets lose inline formatting (`\textbf{}` inside the bullet) because the replacement is plain escaped text.
- The skills lexicon is curated and English-centric; unknown tools fall back to LLM naming and token heuristics.
