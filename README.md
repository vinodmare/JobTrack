# JobTrack

[![CI](https://github.com/OWNER/REPOSITORY/actions/workflows/ci.yml/badge.svg)](https://github.com/OWNER/REPOSITORY/actions/workflows/ci.yml)

> Replace `OWNER/REPOSITORY` in the badge URLs after creating and pushing to your GitHub repository.

A job-application tracker: **Spring Boot 3 / Java 21** REST API, **React 18 + Vite + TypeScript + Tailwind CSS 4** frontend, **MySQL 8**, JWT auth (15-minute access token + 7-day refresh token).

## Architecture

```mermaid
flowchart LR
  Browser[Candidate browser] --> DNS[Route 53 DNS]
  DNS --> ALB[HTTPS Application Load Balancer / ACM]
  ALB -->|/ and static assets| Frontend[ECS Fargate frontend]
  ALB -->|/api and health| Backend[ECS Fargate Spring Boot]
  Backend -->|private TLS| MySQL[(RDS MySQL)]
  Backend -->|TLS, cache and shared quotas| Redis[(ElastiCache Redis)]
  Backend -->|private IAM task role| S3[(Private versioned resume bucket)]
  Backend --> Secrets[AWS Secrets Manager]
  Backend --> Logs[CloudWatch Logs and alarms]
  GitHub[GitHub Actions] -->|OIDC short-lived role| ECR[ECR images]
  ECR --> Frontend
  ECR --> Backend
```

The local Compose setup uses MySQL and Redis containers, a local resume volume, and local resume analysis by default. AWS uses ECS Fargate because it keeps the backend/frontend containers while removing EC2 host maintenance. RDS and Redis stay in private subnets; only the ALB accepts public traffic.

## Screenshots and live demo

No live demo or real screenshot is published yet: this workspace has no GitHub repository, AWS account configuration, domain, or deployed stack. After deployment, capture the real dashboard and main workflows in `docs/screenshots/` and add them here. The project does not include fabricated screenshots.

> **Verification:** Phase 0 established and verified the original local stack. See [Verification status](#verification-status) for what has and has not been rerun after Phases 5–9. GitHub Actions has not run because this project does not yet have a GitHub repository.

## Prerequisites

| To run with Docker (recommended) | To develop locally |
|---|---|
| Docker 24+ with Compose v2 | JDK 21, Maven 3.9+, Node 20+ (22 recommended), a MySQL 8 server |

## Run everything (one command)

```bash
docker compose up --build
```

On Windows PowerShell, open the updated project folder and run:

```powershell
Set-Location 'C:\path\to\jobtrack'
docker compose up --build -d
docker compose ps
```

No `.env` file is needed; every variable has a dev-only default. When it is healthy:

| What | URL |
|---|---|
| App | http://localhost:3000 |
| API | http://localhost:8080 |
| Swagger UI (use **Authorize** with an access token) | http://localhost:8080/swagger-ui.html |
| Health | http://localhost:8080/actuator/health |

The default `dev` profile seeds a demo account: **demo@jobtrack.dev / Password123!** (5 applications, 3 interviews). Set `SPRING_PROFILES_ACTIVE=prod` to skip the seed and to make the backend refuse the placeholder JWT secret.

To override anything: `cp .env.example .env` and edit it.

## Run for development

```bash
# 1. database (or use your own MySQL and adjust DB_URL / DB_USERNAME / DB_PASSWORD)
docker compose up mysql -d

# 2. backend (http://localhost:8080)
cd backend
export DB_PASSWORD=jobtrack_dev_password JWT_SECRET=dev-only-insecure-secret-change-me-0123456789abcdef SPRING_PROFILES_ACTIVE=dev
mvn spring-boot:run

# 3. frontend (http://localhost:5173)
cd frontend
cp .env.example .env     # VITE_API_BASE_URL=http://localhost:8080
npm install
npm run dev
```

## Tests

```bash
cd backend  && mvn -B verify          # JUnit 5 + MockMvc + Testcontainers (needs Docker running)
cd frontend && npm test              # Vitest + React Testing Library
cd frontend && npm run build         # type-check + production build
scripts/smoke-test.sh                # curl walkthrough against a running stack (needs curl + jq)
```

`mvn -B verify` uses Maven Failsafe to run the backend `*IT` integration tests against a disposable MySQL 8 container. Backend test classes: `AuthIT`, `ApplicationIT`, `InterviewIT`, `CrossUserAccessIT`, `ResumeIT`, and `ResumeAnalysisIT` (user B against user A's data: every foreign id must return 404, and A's data must be unchanged afterwards).

## Continuous integration

The workflow in [`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs backend verification, frontend build/tests, and Terraform format/validation on pushes and pull requests. The AWS deployment workflow is separate and only runs on `main` or when started manually. The badge above is a placeholder until the project has a GitHub owner and repository name.

## API overview

All routes except `/api/auth/register|login|refresh|password-reset/request|password-reset/confirm` need `Authorization: Bearer <access token>`.

| Method | Path | Notes |
|---|---|---|
| POST | `/api/auth/register` `/login` `/refresh` | returns `{accessToken, refreshToken, tokenType, expiresIn, user}`; refresh tokens rotate and replay revokes their family |
| POST | `/api/auth/password-reset/request` | sends a single-use reset link with the same response for known and unknown emails |
| POST | `/api/auth/password-reset/confirm` | consumes a single-use reset token, changes the password, revokes old refresh sessions, and establishes a new session |
| POST | `/api/auth/password/change` | verifies the current password, changes it, revokes other refresh sessions, and establishes a new session |
| POST | `/api/auth/logout` | revokes the signed-in session's refresh token |
| POST | `/api/auth/logout-all` | revokes all of the signed-in user's refresh sessions |
| GET | `/api/auth/me` | current user |
| DELETE | `/api/auth/account` | requires `{"password":"..."}`; deletes the account and cascades owned rows/files |
| GET | `/api/applications` | `status`, `q` (company or role), `page` (0-based), `size` (1-100), `sort=field,asc\|desc` |
| POST | `/api/applications` | 201 |
| GET / PUT / DELETE | `/api/applications/{id}` | DELETE archives the row and returns 204 |
| PATCH | `/api/applications/{id}/status` | `{"status":"OFFER"}` |
| GET | `/api/applications/{id}/history` | chronological status-change timeline |
| GET | `/api/applications/archived` | caller's archived applications; use POST `/{id}/restore` to restore |
| GET | `/api/applications/export.csv` | caller-owned active applications, formula-safe CSV |
| GET | `/api/applications/stats` | `{total, byStatus:{...every status...}}` |
| GET / POST | `/api/applications/{id}/interviews` | |
| GET / PUT / DELETE | `/api/applications/{id}/interviews/{iid}` | |
| POST | `/api/resumes` | multipart `file`; PDF (up to 10 pages) or DOCX, each up to 5 MB |
| POST | `/api/resumes/analyze` | multipart `file` plus optional `targetRole` and `jobDescription`; upload and analyze in one call |
| GET | `/api/resumes` | caller-owned resume summaries |
| GET | `/api/resumes/{id}` | parsed preview with contact details removed |
| POST | `/api/resumes/{id}/primary` | select the caller's primary resume |
| DELETE | `/api/resumes/{id}` | permanently deletes caller-owned PDF and metadata |
| POST | `/api/resumes/{id}/analysis` | optional `targetRole`, `jobDescription`; returns a validated score report and saves history |
| GET | `/api/resumes/{id}/analysis` | caller-owned analysis history, newest first |
| POST | `/api/ai/career-guidance` | validated action plan from a caller-owned resume, target role, optional job description, and aggregate tracker context |
| GET | `/api/ai/career-guidance/history?resumeId={id}` | caller-owned saved career plans, newest first |
| GET | `/api/jobs` | `q`, `location`, `remote`, `minSalary`, `page`, `size` filters |
| GET | `/api/jobs/sources` | provider enabled state and attribution URLs |
| GET | `/api/jobs/search` | live JSearch proxy with keyword, location, work mode, experience, employer, salary, date, and cursor pagination |
| GET | `/api/jobs/job-details` | live JSearch details by `job_id` and optional country |
| POST | `/api/jobs/search/track` | creates a normal wishlist application from a live listing |
| POST | `/api/jobs/{id}/track` | creates a WISHLIST application with source `DISCOVERED` |
| POST | `/api/jobs/{id}/dismiss` | hides a listing from the current user's results |
| GET / POST | `/api/saved-searches` | list/create caller-owned saved searches |
| PUT / DELETE | `/api/saved-searches/{id}` | update/delete a caller-owned saved search; foreign ids return 404 |
| GET | `/api/matches` | ranked private matches with weighted score breakdown, matched and missing skills |
| GET / PUT | `/api/matches/preferences` | caller-owned location, work arrangement, salary, preferred roles/skills, experience level, recommendation threshold, and email frequency |
| GET | `/api/matches/recommendations` | private recommendation email history and queued/sent/failed status |
| GET / PUT | `/api/notifications/preferences` | opt-in follow-up, interview, weekly, strong-match, new-login, and password-change email settings |
| POST | `/api/email/gmail/connect` | begin user-consented Gmail read-only OAuth |
| GET / DELETE | `/api/email/gmail` | read connection state or disconnect and delete stored tokens |
| POST | `/api/email/suggestions/scan` | classify pasted message in memory; creates a suggestion for confirmation |
| GET | `/api/email/suggestions` | caller's pending suggestions |
| POST | `/api/email/suggestions/{id}/accept` or `/dismiss` | apply or reject a caller-owned suggestion |
| GET / POST | `/api/applications/{id}/interview-prep` | list history or prepare from a caller-owned application and primary resume |
| POST | `/api/interview-prep/{preparationId}/sessions` | start a private mock interview |
| GET | `/api/interview-prep/sessions/{sessionId}` | read caller-owned mock interview answers and feedback |
| POST | `/api/interview-prep/sessions/{sessionId}/answers` | submit an answer for rubric feedback |
| GET | `/api/analytics` | caller-private funnel, stage time, source, weekly, and skill-gap analytics |

Sortable fields: `company, roleTitle, status, appliedDate, nextFollowUpDate, createdAt, updatedAt, salaryMin`.
Statuses: `WISHLIST APPLIED SCREENING INTERVIEW OFFER REJECTED WITHDRAWN`. Interview types: `PHONE TECHNICAL ONSITE HR`.

Every error has the same shape: `{"timestamp", "status", "message", "fieldErrors":[{"field","message"}]}`.
Another user's id, and a non-existent id, both return **404**, so existence is never leaked.

## Environment variables

Documented with defaults in [`.env.example`](.env.example).

| Variable | Used by | Purpose |
|---|---|---|
| `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `MYSQL_PORT` | mysql, compose | DB name/credentials; host port is bound to 127.0.0.1 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | backend | JDBC connection (compose derives them from the MYSQL_* values). `DB_PASSWORD` has no default |
| `JWT_SECRET` | backend | HMAC key, **min 32 chars, no default in the app**. The `dev-only-…` placeholder is accepted only under the `dev`/`test` profiles |
| `JWT_ACCESS_TTL_MINUTES` / `JWT_REFRESH_TTL_DAYS` | backend | default 15 / 7 |
| `LOGIN_MAX_ATTEMPTS` / `LOGIN_WINDOW_MINUTES` | backend | failed sign-ins allowed per IP+normalized email, then throttle window; default 5 / 15 |
| `RESUME_STORAGE_PATH` | backend | private local PDF/DOCX directory (Compose mounts a named volume at `/data/resumes`) |
| `RESUME_MAX_SIZE_BYTES` | backend | upload limit, capped at 5 MiB |
| `OPENAI_API_KEY`, `OPENAI_MODEL` | backend | optional OpenAI key and model (`gpt-5.4-mini` default); local mode ignores the key |
| `AI_CONNECT_TIMEOUT_SECONDS`, `AI_READ_TIMEOUT_SECONDS` | backend | provider connection and response timeouts, default 10 and 120 seconds |
| `AI_PROVIDER`, `AI_API_KEY`, `AI_BASE_URL`, `AI_MODEL` | backend | provider settings. `local` is the default and needs no key. `openai-compatible` enables the optional remote provider |
| `AI_ANALYSIS_PER_MINUTE` / `AI_ANALYSIS_PER_DAY` | backend | per-user remote AI quota (default 3/minute and 10/day; shared Redis when enabled) |
| `JOB_DISCOVERY_ENABLED` | backend | master switch for provider polling; default `false` |
| `JOB_DISCOVERY_INITIAL_DELAY_MS`, `JOB_DISCOVERY_REFRESH_DELAY_MS` | backend | first polling delay and interval; default 2 minutes / 6 hours |
| `ARBEITNOW_ENABLED` | backend | no-key feed; default `false`; refreshes every six hours when enabled |
| `ADZUNA_ENABLED`, `ADZUNA_APP_ID`, `ADZUNA_APP_KEY` | backend | optional feed requiring personal API credentials |
| `ADZUNA_COUNTRY` / `JOB_DISCOVERY_PAGE_SIZE` | backend | two-letter Adzuna market (default `gb`) and bounded Adzuna result count (maximum 50) |
| `CORS_ALLOWED_ORIGINS` | backend | comma-separated browser origins |
| `REDIS_CACHE_ENABLED`, `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `REDIS_SSL_ENABLED` | backend | Redis analytics/analysis caches and atomic shared login/AI quotas; Compose defaults use its private Redis service |
| `SPRING_PROFILES_ACTIVE` | backend | `dev` (seed data), `test`, or `prod` |
| `MAIL_ENABLED`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` | backend | optional queued SMTP; defaults disabled. Gmail App Password setup: `smtp.gmail.com`, port `587`, auth and STARTTLS enabled |
| `MAIL_POLL_MS`, `MAIL_INITIAL_DELAY_MS` | backend | background queue poll interval and initial delay |
| `PUBLIC_BASE_URL`, `PUBLIC_API_URL` | backend | links in opt-in notification emails |
| `RAPIDAPI_KEY`, `RAPIDAPI_HOST`, `JSEARCH_COUNTRY` | backend | optional live JSearch access; subscribe to JSearch on RapidAPI; the key is never sent to the browser |
| `JSEARCH_MONTHLY_REQUEST_BUDGET` | backend | shared monthly cap for interactive and scheduled calls; default 180 |
| `JSEARCH_DISCOVERY_ENABLED`, `JSEARCH_DISCOVERY_*` | backend | opt-in rotating scheduled ingestion; defaults to one query per six-hour cycle in Bengaluru, India |
| `GMAIL_ENABLED`, `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET`, `GMAIL_REDIRECT_URI`, `GMAIL_TOKEN_ENCRYPTION_KEY` | backend | optional Gmail OAuth; token encryption key is base64 for exactly 32 bytes |
| `AWS_REGION`, `RESUME_S3_BUCKET` | backend | production-only S3 storage; ECS task role supplies credentials, never static AWS keys |
| `BACKEND_PORT`, `FRONTEND_PORT` | compose | host ports (8080 / 3000) |
| `VITE_API_BASE_URL` | frontend | API URL **as seen by the browser**; inlined at build time |

The compose file contains dev-only default passwords so it starts with zero setup. They protect nothing real; set your own for any shared deployment. No real secret is committed, and `.env` is git-ignored.

### Optional provider setup

Live jobs, remote AI scoring, and email delivery are optional. Resume analysis works locally with `AI_PROVIDER=local` and requires no API key. JSearch returns a configuration error until its key is set.

1. **JSearch:** create a RapidAPI account and subscribe to the [JSearch API](https://rapidapi.com/letscrape-6bRBa3QguO5/api/jsearch), then copy your key into `RAPIDAPI_KEY` in `.env`. Keep it server-side. The backend uses `/search-v2` cursor pagination and `/job-details`, caches pages for 15 minutes, applies per-user limits, and enforces the shared monthly request budget. Check the provider's [current plan page](https://www.openwebninja.com/api/jsearch) before enabling scheduled ingestion; the 180-call default leaves capacity for manual searches.
2. **OpenAI, optional:** set `AI_PROVIDER=openai-compatible`, `OPENAI_API_KEY`, and `OPENAI_MODEL` to use the remote provider. The default local mode ignores the key. Other AI features use labeled demo responses in local mode.
3. **Gmail SMTP:** enable 2-Step Verification and create a [Google App Password](https://support.google.com/mail/answer/185833). Put it in `MAIL_PASSWORD`; set `MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, `MAIL_USERNAME` to the Gmail address, `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true`, and `MAIL_ENABLED=true`. The Gmail OAuth connection used for reading application emails is a separate, read-only feature.

After updating `.env`, restart and rebuild the backend container:

```powershell
docker compose up --build -d backend
docker compose logs -f backend
```

To store JSearch listings for the shared Discover and Job matches pages, set `JOB_DISCOVERY_ENABLED=true` and `JSEARCH_DISCOVERY_ENABLED=true`. Keep `JSEARCH_DISCOVERY_QUERIES_PER_RUN=1` and the six-hour refresh for the default budget; the scheduler rotates through `JSEARCH_DISCOVERY_TERMS`. Set `JSEARCH_DISCOVERY_LOCATION` and `JSEARCH_DISCOVERY_COUNTRY` for your market. Scheduled ingestion is disabled by default. Rebuild the backend so Flyway applies V15 and the container receives the new settings.

## Design notes

- **Authorization:** every repository lookup is scoped by the caller's id (`findByIdAndUserId`, a `userId` predicate on list queries); interviews are authorised through their parent application. There is no code path that loads by id alone.
- **Schema:** Flyway only (`ddl-auto=validate`). Enums are `VARCHAR` + `CHECK` constraints, mapped with `@JdbcTypeCode(VARCHAR)` so Hibernate 6 does not expect native MySQL ENUMs. Indexes on `user_id`, `status`, `applied_date` (+ `(user_id, status)`).
- **Tokens:** the access token lives in memory only; the refresh token is in `localStorage` so reloads keep you signed in. Refresh JWTs are SHA-256 hashed in the database, rotated on use, and family-revoked on replay. Logout revokes one session; logout-all revokes all sessions. A stolen access token remains usable until its short expiry (15 minutes). An XSS bug could steal the refresh token; httpOnly cookies would avoid that but need CSRF protection.
- **Browser security:** Spring Security supplies API security headers and the Nginx frontend sets a Content Security Policy, frame denial, MIME sniffing protection, referrer policy, permissions policy, and HSTS for HTTPS deployments. CORS is limited to `CORS_ALLOWED_ORIGINS`. These are the Spring/Nginx equivalents for this Java architecture rather than adding a separate Express/Helmet server.
- **Login throttling:** failed sign-ins are keyed by a SHA-256 of the immediate peer IP and normalized email. `RateLimitStore` uses an atomic Redis counter in Compose and prod, and an expiring in-memory store for tests/local development when Redis is off.
- **Applications:** status transitions are retained as an owner-scoped timeline; tags and source are stored separately; delete is a reversible archive; CSV export neutralizes spreadsheet formulas. Follow-up dates cannot precede the application date.
- **Resumes:** Flyway `V5` stores owner-scoped metadata and contact-stripped parsed text. PDF and DOCX files up to 5 MiB are stored outside the web root behind `FileStorage`; PDFs also have encryption, text extraction, and 10-page checks. The deterministic parser uses `resume/skills-taxonomy.txt`; it does not call an AI service. Setting a primary locks the owner row so concurrent selection/upload operations cannot create multiple primary resumes.
- **Resume analysis:** Flyway `V6` stores score/history metadata; `V12` adds the complete versioned report. Local mode scores extracted text using recognized headings, action words, measurable details, and a skill vocabulary. Optional job matching measures recognized keyword overlap. Scores are estimates and do not assess visual layout or guarantee ATS results. The optional remote provider uses structured outputs and Bean Validation. `POST /api/resumes/analyze` accepts PDF or DOCX and saves analysis history.
- **Job discovery:** Flyway `V7` stores globally deduplicated listings and user-owned saved, dismissed, and tracked state; `V15` stores work arrangement and refresh time. Arbeitnow needs no key; Adzuna needs an app ID and key; JSearch is the optional live search and scheduled source. Provider calls use a server-side proxy, cached cursor pages, per-user throttling, and a shared monthly request budget. Scheduled ingestion is off by default; when enabled a database lease coordinates polling and JSearch rotates a bounded role query each six-hour cycle. Stale listings expire after 90 days and results retain source attribution plus posted/refreshed dates. See [Arbeitnow's API](https://www.arbeitnow.com/blog/job-board-api) and [terms](https://www.arbeitnow.com/terms), Adzuna's [API terms](https://developer.adzuna.com/docs/terms_of_service), and the [JSearch API/plan details](https://www.openwebninja.com/api/jsearch). Do not scrape sites that prohibit automated collection.
- **Tailwind:** Tailwind CSS 4 utilities are being introduced incrementally while the semantic `styles.css` components remain available during migration.

## Phase 1 — Essential hardening

- Flyway `V3` stores refresh-token hashes, expiry, session family, user-agent and revocation/replacement links. Each refresh rotates the token; reuse revokes that session family. `POST /api/auth/logout` revokes one session and `/logout-all` revokes all of the user's refresh sessions.
- Passwords require at least 12 characters and no more than 72 UTF-8 bytes. Emails are trimmed and lower-cased before registration/login. Failed login attempts are limited to 5 per peer IP + normalized email over 15 minutes by default.
- Flyway `V4` adds application source, archive timestamp, status history and tags. Active/archive lists, restore, an accessible status timeline, follow-up date validation and formula-safe CSV are available.
- The dashboard supports native HTML drag-and-drop while retaining the labelled status selector. Tailwind 4 is configured with Vite; semantic styles remain for gradual migration. An explicit theme control persists the user's light/dark choice, and the layout adapts to narrow screens.
- `ApplicationService` and `InterviewService` communicate through the `ApplicationAccess` interface. User and application code now live in feature packages, with the rest of the existing modules left in place until their phases touch them.

In dev/test, the login throttle uses an expiring in-memory implementation. Compose/prod switch it to atomic Redis counters so all backend tasks share the same limit. Stateless access JWTs remain usable until their short expiry after logout.

## Phase 2 — Resume upload and parsing

- Flyway `V5` stores each resume's owner, original display name, generated storage key, size, SHA-256, contact-stripped parsed text and timestamps. A user-row lock and indexed primary flag permit at most one primary resume per user.
- `POST /api/resumes` accepts text-based PDFs up to 5 MiB and 10 pages, and DOCX files up to 5 MiB. Extension and file signatures are checked; corrupt, scanned/textless, encrypted, and over-page-limit PDFs receive a standard 400 response.
- The local `FileStorage` implementation writes UUID-named files under a private directory mounted as the Compose `resume_data` volume. `RESUME_STORAGE_PATH` can point local development at a different path. Raw file keys never appear in API responses.
- Deterministic parsing identifies common resume sections, taxonomy skills, education and an approximate years-of-experience value. The parsed preview strips email, phone, address-label and URL lines; no model or API key is involved.
- The Resumes page supports file selection and drag-and-drop, upload progress, parsed preview, primary selection and deletion. `DELETE /api/auth/account` requires the current password, removes private resume files and cascades database-owned rows.

## Phase 3 — AI resume analysis

- The `ai` module provides a local resume analyzer and an optional OpenAI Chat Completions adapter. Local analysis uses no network calls and produces text-based estimates. Other AI features return labeled demo responses in local mode. Remote reports use structured outputs and Bean Validation.
- Versioned instructions live under `backend/src/main/resources/prompts/`. Resume text is contact-stripped again before external use, the leading contact/name block is dropped, controls are removed, and resume/job-description lengths are capped. Both text blocks are explicitly marked untrusted; prompt-injection instructions inside them are ignored. Target role and job description are optional.
- `POST /api/resumes/{id}/analysis` returns overall and ATS scores, evidence summary, detected skills, years estimate, section feedback, improvements, optional job match, sub-scores, strengths, weaknesses, rewrites, and keyword gaps. `POST /api/resumes/analyze` accepts a PDF/DOCX and analyzes it in one call. `GET` on the history route returns newest-first reports. All operations verify resume ownership; deleting a resume cascades its analysis records.
- Reports are persisted with prompt version, model, token counts, latency, and cache status. Cache keys hash the sanitized content, target role/job description, prompt version, and model. `AnalysisCache` uses Redis in Compose/prod and a bounded in-memory implementation in dev/test. Per-user limits default to 3 per minute and 10 per UTC day; production quotas are atomic and shared through Redis.
- The analysis page displays overall and ATS scores, evidence summary, skills, section feedback, strengths, weaknesses, rewrite suggestions, missing keywords, action plan, optional job fit, history, and score trend. It warns that model rewrites are examples the candidate must verify.
- **Interview explanation:** “I kept the model behind an interface so local demos and tests need no API key. I remove contact details before provider calls, cap and delimit user text as untrusted, validate the JSON before persisting it, retry one malformed response, and store version/model/token/latency metadata for each report. Owner checks happen before every resume analysis operation.”
- **Likely interview questions:**
  - *Why an interface and fake provider?* I can test the application without network access or API keys, then change providers without changing analysis or storage logic.
  - *How do you handle prompt injection?* The input is contact-stripped, length-capped, marked untrusted, and surrounded by delimiters; the model is told to ignore commands inside it. Then the response is parsed and validated before persistence, with one retry for malformed output.
  - *What happens when a provider is down or returns invalid data?* Provider errors and a second invalid result become the same clean 502 response. Raw provider text is never sent to the client or logged.

## Phase 4 — Job discovery

- `GET /api/jobs` supports keyword, location, remote status, minimum salary, and stable pagination. Listings are shared source data; dismissed and tracked state is filtered separately for each account.
- “Track this” creates a normal `WISHLIST` application with `DISCOVERED` source, initial status history, and a `discovered` tag. “Dismiss” only hides that listing for that user.
- Saved searches support create/list/update/delete with owner checks. Their frequency is stored as a preference; this phase does not send alerts.
- Arbeitnow and Adzuna remain optional configured feeds. The Discover page also uses JSearch through a backend proxy. RAPIDAPI_KEY stays on the server, `/search-v2` pages use provider cursors, responses are cached for 15 minutes, provider calls have per-user and monthly quotas, and external jobs can be added to the standard Wishlist flow. Match percentages use the signed-in user's primary resume and existing deterministic scorer; no resume means no percentage is shown.
- The UI provides attribution and source links. Review current provider terms before enabling a feed, particularly before commercial use.
- To enable the free feed, set `JOB_DISCOVERY_ENABLED=true` and `ARBEITNOW_ENABLED=true` in `.env`, then rebuild. The first refresh runs two minutes after backend startup and repeats every six hours. To ingest JSearch too, set `JSEARCH_DISCOVERY_ENABLED=true`, `RAPIDAPI_KEY`, and review your plan and `JSEARCH_MONTHLY_REQUEST_BUDGET`. Adzuna needs an ID and key from its developer portal.
- Provider listings are untrusted text, stripped to plain text and length-limited. Requests have bounded response size and connect/response timeouts. Resilience4j retries once and opens a circuit after repeated failures. A database lease coordinates scheduled refresh; stale listings expire after 90 days.
- **Interview explanation:** “The source adapters normalize external feeds into a shared listing model. Listings can be visible to everyone, while save, dismiss, and track state is scoped to each account. Tracking goes through the existing application boundary, so it creates a standard wishlist record with status history. Feed polling is opt-in, resilient, and coordinated by a database lease.”
- **Likely interview questions:**
  - *Why keep listings separate from applications?* One source listing can be visible to many users; a user's tracker state is private. Tracking creates a normal application only when requested.
  - *How do you avoid duplicates?* Normalize title, employer, and location into a SHA-256 key and enforce unique provider IDs in MySQL.
  - *How are feed failures handled?* Calls have timeouts and response-size caps, get one retry, and use a per-source circuit breaker. A failed source does not stop the other provider or the app.
  - *Why are feeds disabled by default?* The app starts without provider credentials or third-party traffic; users can opt in to the free source or configure Adzuna.

## Phase 5 — Intelligent job matching

- Flyway `V8` stores caller-owned job matches and matching preferences, with unique constraints and foreign keys tying the match to the user's resume and the shared listing. Flyway `V14` extends those preferences with job roles, skills, experience, a minimum recommendation score, and an email frequency setting.
- `MatchScorer` uses fixed, documented weights for skill overlap, seniority, location/remote preference, and salary fit. It returns the component scores, weights, matched/missing skills, and a plain-language explanation. Scores work without an LLM key; embeddings and generated explanations were left out because the deterministic score is easy to explain and test.
- Matching refreshes after resume/job changes using bounded async work. `GET /api/matches` ranks the signed-in user's results, and preferences are private and owner-scoped. Tailoring a discovered listing pre-fills the resume analyzer with its role and description.
- Table-driven scorer tests cover score components and ordering stability. Integration coverage checks another account cannot read a user's matching preferences or results.

## Phase 6 — Notifications and email tracking

- Flyway `V9` adds per-user digest preferences, encrypted Gmail token storage, and pending status suggestions. Flyway `V13` adds per-type email preferences, durable queue retries, and a `mail_logs` attempt history. Welcome, application activity, resume activity, daily follow-up/interview reminders, weekly summaries (applications, interviews, offers), and opted-in 100% match alerts are queued with dedupe keys.
- Gmail access requests the read-only scope and starts only after the user connects an account. Polling stores no raw message body. Rules classify messages into suggestions; users confirm or dismiss each suggestion before application status changes. Pasted-email classification is the no-OAuth fallback and is processed in memory.
- SMTP and Gmail credentials are optional environment configuration. Delivery remains off by default. SMTP happens on a scheduled worker, not in API requests; temporary failures retry with backoff, while repeated failures are recorded. Emails include responsive HTML, plain text, preferences, and unsubscribe links. Gmail OAuth is still read-only for email status suggestions; Gmail SMTP sending can use an App Password.

### Recommendation emails and account security

- Daily at 09:00 UTC, the recommendation worker finds unseen matches above each user's configured score threshold and filters them using preferred role, skill, and experience settings. It places up to five into one email through the retryable outbox. Users can choose never, daily, or weekly delivery and see per-listing queue status on Job matches. SMTP must be enabled for delivery; `NEVER` is the default.
- New browser/device sign-ins and password changes have separate notification toggles. Device recognition stores a one-way hash of a normalized User-Agent; source IPs are not persisted. Password reset requests return the same accepted response for known and unknown accounts. Reset links expire after 30 minutes, are single-use, and only hashes are stored. Resetting/changing a password revokes existing refresh sessions and establishes a new session.
- Flyway `V15` stores distinct remote/on-site/hybrid arrangements and refresh time on discovered listings. `V16` records recommendation email history. `V17` adds security-alert preferences, one-way known-device hashes, and expiring password-reset token storage.

## Phase 7 — AI interview preparation

- Flyway `V10` stores application-linked preparation reports, mock sessions, and per-answer feedback. Reports use the primary resume and discovered job description, strip contact details, and contain technical, SQL, system design, behavioural, and HR questions, sample answers grounded in resume evidence, rubrics, company talking points, and questions to ask.
- A scheduled interview exposes a **Prepare** action. Candidates can start a mock session, submit written answers, and see rubric feedback and an overall score. Ownership is checked through the parent application and session on every endpoint.
- The same `LlmClient` boundary and shared quotas apply. The deterministic fake supports local demos/tests; no interview responses or resume content are written to logs.

## Phase 8 — Advanced analytics

- Flyway `V11` adds indexes for owner/status/time/source analytics and match recency. `GET /api/analytics` returns the user's application funnel and response rate, time in stage, source effectiveness, 12-week application velocity, and skills commonly missing from their matches.
- Analytics use aggregate SQL and a five-minute, per-user Redis cache. Writes evict the relevant user's cache after the transaction commits. If Redis caching is disabled, a short-lived in-memory cache is selected.
- Recharts renders the funnel, stage-time, source, weekly, and skill-gap visualizations. Vite emits the chart dependencies in a separate chunk to keep the main bundle smaller.
- A real MySQL `EXPLAIN` review and multi-user database integration run still need execution in an environment with Docker access.

## Phase 9 — AWS deployment foundation

- The production design is ECS Fargate + ECR + RDS MySQL + ElastiCache Redis + private S3 + HTTPS ALB + Secrets Manager. Terraform provisions private subnets/security groups, one NAT gateway, generated secrets, task IAM roles, 30-day CloudWatch logs, CPU/memory/5xx alarms, and a GitHub OIDC deploy role.
- `backend/Dockerfile` is multi-stage, uses the Java 21 Alpine JRE, runs as UID 10001, exposes an actuator health check, and sets container-aware JVM memory. Compose includes Redis and uses Redis for report/analytics caches and shared login/AI quotas. `dev`, `test`, and `prod` settings are explicit; `prod` fails fast when required secrets, HTTPS origins, S3, or TLS Redis settings are missing.
- `.github/workflows/deploy-aws.yml` builds immutable commit-tagged images, publishes them to ECR, updates ECS task definitions using OIDC short-lived credentials, lets Flyway migrate during backend startup, waits for service health, and supports redeploying a retained tag. ECS circuit breakers roll back unhealthy task definitions.
- Start with [the Terraform deployment guide](infra/terraform/README.md). Terraform formatting and provider-schema validation run in CI. Cloud resources are not provisioned from this workspace: no AWS account credentials, GitHub repository, real domain, issued ACM certificate, or DNS zone were supplied. This is an infrastructure blueprint, not a live deployment.
- **Trade-offs:** a single NAT, Single-AZ RDS, one Redis node, and one task per service lower the starter footprint but are not high availability. Increase counts and enable Multi-AZ after traffic and budget justify them. The app's runtime DB account is also the RDS master account in this starter; before handling real customer data, create and rotate a least-privilege application user.
- **Rollback:** failed ECS health checks automatically return to the last healthy revision. A manual rollback reuses a previous ECR commit tag from the GitHub Actions workflow. Migrations are additive/forward-only; restore an RDS snapshot for data incidents instead of reversing applied SQL. The exact process and cost assumptions are in the Terraform guide.
- **How to explain the design:** “The app stays a modular monolith in Spring Boot. The ALB routes a single HTTPS origin to private frontend and backend tasks, so the browser has no CORS split in production. MySQL stores durable state, Redis supplies shared expiring quotas and caches, and S3 stores resumes behind a task role. GitHub OIDC exchanges a job token for short-lived AWS access; no AWS keys live in GitHub.”
- **Likely interview questions:**
  - *Why Fargate instead of EC2?* The project is already containerized, and Fargate removes host patching and capacity management; the cost is higher idle network/load-balancer spend than a single small VM.
  - *How are secrets supplied?* Terraform generates them into Secrets Manager and ECS injects them when a task starts. AWS credentials for S3 come from the task role, not static access keys.
  - *How do you deploy and roll back?* The workflow uses OIDC to publish a SHA-tagged image and update ECS. Flyway applies additive migrations before health checks pass; ECS rolls back a failed revision, and a previous retained tag can be redeployed manually.

## Career guidance

- The Career guidance page accepts a target role and optional job description, uses the user's selected resume and aggregate tracker counts, and generates a structured career summary, priority actions, skill practice plan, application strategy, and interview plan. Contact details are stripped before model calls; the prompt treats uploaded text as untrusted data and tells the model not to invent qualifications or results.
- Reports are validated, saved per user/resume, reused for identical inputs/model versions, and available in history. Local analysis does not consume the remote AI quota. Local scores use text rules and the vocabulary in `resume/skills-taxonomy.txt`.
- Flyway `V18` creates `career_guidance_reports`. Local mode returns a labeled demo plan. The frontend route is `/career-guidance`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| Backend exits: `JWT_SECRET must be set and at least 32 characters` | Set `JWT_SECRET` (`openssl rand -base64 48`) |
| Backend exits: `development JWT_SECRET placeholder may only be used with the dev profile` | You are on a non-dev profile with the placeholder secret; set a real one |
| Backend: Flyway `Detected resolved migration not applied to database` in dev | The retained local volume has the legacy `V100` demo seed, while the newer app has `V3`–`V11`. The dev profile permits these pending migrations to catch up out of order. Rebuild and restart with `docker compose up --build -d`; keep the MySQL volume. |
| Backend: `Schema-validation: wrong column type` | A migration and an entity disagree. Fix the entity or add a new Flyway migration; never edit an applied one |
| Backend cannot connect to MySQL | Wait for the mysql healthcheck, or check `DB_URL` / credentials. Changed `MYSQL_*` values after first start? Run `docker compose down -v` (deletes DB data) |
| Backend cannot connect to Redis | Check `docker compose ps redis`, then compare `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, and `REDIS_SSL_ENABLED`; Compose uses host `redis`, port `6379`, the dev-only password in `.env.example`, and no TLS |
| Actuator health reports Redis `NOAUTH HELLO` | The Redis URL must not override the separate host/password settings. Compose now supplies `REDIS_HOST`, `REDIS_PORT`, and `REDIS_PASSWORD` separately so Spring authenticates to the password-protected Redis service. Rebuild the backend image. |
| Actuator health reports mail down while mail is disabled | The mail health indicator follows `MAIL_ENABLED`; with mail disabled, it is excluded from the overall app health check. |
| Browser: CORS error | Add the page's origin to `CORS_ALLOWED_ORIGINS` and restart the backend |
| Resume analysis returns 502 | Set `AI_PROVIDER=local` for local analysis and rebuild the backend. Remote mode requires a working provider configuration |
| Resume analysis returns 429 | Wait for the per-minute or daily quota window to reset, or adjust `AI_ANALYSIS_PER_MINUTE` / `AI_ANALYSIS_PER_DAY` for local development |
| Frontend calls the wrong host | `VITE_API_BASE_URL` is baked in at build time: rebuild (`docker compose up --build`) |
| Port already in use | Change `BACKEND_PORT`, `FRONTEND_PORT` or `MYSQL_PORT` |
| `mvn -B verify` fails to start the DB | Start Docker Desktop with Linux containers enabled; Testcontainers starts a temporary MySQL 8 container |

## Verification status

Verified locally on Windows on 2026-12-19:
- **Backend:** `mvn verify -q` passes the unit suite and MySQL 8 Testcontainers integration suite. Flyway V1–V13 all applied successfully in the disposable integration database.
- **Frontend:** `npm run build` passes and `npm test -- --reporter=dot` passes all 30 tests across 3 files. UI tests use an in-memory API fake, not a running live JSearch/OpenAI/Gmail provider.
- **Compose:** `docker compose --env-file .env.example config --quiet` passes. The full application Compose stack was not restarted during this implementation pass.
- **Terraform:** `terraform fmt -check -recursive` and `terraform validate` were verified in the earlier phase; no `terraform apply` was run.
- **External providers:** JSearch, OpenAI, and SMTP delivery need user credentials. Their live provider requests and inbox delivery were not exercised in this workspace.
- **AWS/GitHub:** no AWS resources were provisioned and no GitHub Actions run exists yet because this project copy has no GitHub repository, AWS account configuration, domain, or issued ACM certificate. Replace `OWNER/REPOSITORY` in the badge after publishing the repository and complete the setup in [the Terraform deployment guide](infra/terraform/README.md).
