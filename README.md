# DeutschPath

A guided German school for Tunisian learners (A0 → B2): structured lessons, server-graded
exercises and lesson checks, spaced-repetition vocabulary, persistent progress, and an AI teacher
that explains in Tunisian Derja.

| Part | Stack |
|---|---|
| Frontend | Angular 22 (standalone, zoneless, signals), Tailwind v4, Angular CDK — `frontend/` |
| Backend | Spring Boot 3.5 (Java 21) modular monolith, Spring Security (JWT), JPA, Flyway — `backend/` |
| Database | PostgreSQL 17 (Docker Compose) |
| AI | Provider-independent `LlmClient`; Anthropic adapter (official Java SDK) |

Design/product plan: [`docs/MASTER_PLAN.md`](docs/MASTER_PLAN.md).

---

## Quick start (local development)

Prerequisites: Docker Desktop, Java 21, Maven 3.9, Node 22+ with **pnpm** (npm's global install on
the original dev machine was broken, so the project uses pnpm).

```bash
# 1. Secrets (never committed): copy and fill in — generate values with `openssl rand -base64 48`
cp .env.example .env            # set DB_PASSWORD and JWT_SECRET at least

# 2. Database
docker compose up -d db         # PostgreSQL 17 on 127.0.0.1:5433, persistent volume `pgdata`

# 3. API  (dev profile = loads .env + the labelled sample curriculum)
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev      # http://localhost:8088

# 4. Web app
cd ../frontend
pnpm install
pnpm start                      # http://localhost:4200  (proxies /api → :8088)
```

- API documentation (Swagger UI): http://localhost:8088/api/docs
- Health: http://localhost:8088/actuator/health
- The API listens on **8088** (8080 is commonly taken, e.g. by Oracle XE's listener).

**Teacher/admin account:** set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` (≥ 12 chars)
in `.env`; the account is created once at startup. The staff area is at `/admin`.

**Full stack in containers:** `docker compose --profile app up -d --build` (API + DB).

### Enabling the AI teacher (optional)

Without configuration the app works fully and the tutor says it is unavailable. To enable it:

```dotenv
TUTOR_PROVIDER=anthropic
TUTOR_API_KEY=sk-ant-...
# TUTOR_MODEL=claude-opus-5-5     # default; claude-sonnet-5-5 / claude-haiku-5-5 cost less
# TUTOR_EFFORT=low                # conversational tutoring; raise only if quality needs it
# TUTOR_DAILY_MESSAGE_LIMIT=30  TUTOR_DAILY_TOKEN_LIMIT=60000  TUTOR_MONTHLY_TOKEN_BUDGET=5000000
```

---

## Tests

```bash
cd backend  && mvn test                         # 77 tests: unit + integration on a real PostgreSQL (Testcontainers; Docker must run)
cd frontend && pnpm exec ng test --watch=false  # 46 unit/component tests (Vitest)
cd frontend && pnpm build                       # production build
```

Browser journey against the running stack (register → onboarding → lesson → practice → check →
reload/session restore → revision → locked lesson → mobile RTL → tutor → logout → staff area):

```bash
cd e2e && pnpm init && pnpm add puppeteer-core
ADMIN_EMAIL=... ADMIN_PASSWORD=... node journey.mjs ./shots   # uses the local Chrome install
```

What the suites verify: registration/login/refresh rotation/reuse detection/logout, rate limiting,
expired/forged tokens, role isolation (students get 403 on `/api/admin/**`), **student data
isolation** (another student's cards, notifications, sessions, tutor conversations → 404),
curriculum loaded from PostgreSQL with lock states, draft invisibility, grading of every exercise
type, completion rules, progress surviving logout/login, dashboard built from real data, quotas and
failure handling of the tutor (fake LLM, no network), migrations from a clean database.

---

## Architecture

```
backend/src/main/java/com/deutschpath/
├─ auth/          register, login, refresh (rotating, hashed, reuse detection), logout, rate limit
├─ user/          accounts, roles, student profiles, onboarding, bootstrap admin
├─ curriculum/    course → level → module → lesson (+ objectives, examples, resources); admin authoring
├─ exercise/      exercise engine (7 types), grading, assessments, AnswerEvaluator port; admin authoring
├─ progress/      lesson progress & unlock rules, skills, repeated mistakes, achievements, events
├─ vocabulary/    SM-2 deck (filled from completed lessons), revision sessions
├─ tutor/         LlmClient port, Anthropic adapter, context builder, quotas, conversations
├─ notification/  in-app notifications
├─ dashboard/     read models: dashboard, progress analytics, revision
├─ admin/         staff review of students
└─ common/        security config, error handling (problem+json), properties
```

- **Modules talk through services and small SPIs** (`CurriculumSpi`, `CompletionEvidence`) plus
  domain events (`LessonCompleted` → vocabulary enrollment, achievements, notifications). No module
  reads another module's tables.
- **Progression:** a lesson unlocks when its published prerequisites are completed (placement can
  skip earlier levels). Completion is decided by the server (`ASSESSMENT_PASSED`,
  `EXERCISES_ATTEMPTED`, `MANUAL`). Students only ever see `PUBLISHED` content.
- **Grading:** deterministic on the server; answer keys never leave it. `SHORT_ANSWER` goes through
  `AnswerEvaluator` (AI integration point) and stays `PENDING_REVIEW` — never counted correct —
  until evaluated.
- **AI teacher:** context is rebuilt per message from the student's own data (level, goal, script
  preference, current lesson objectives/explanation/examples, mastery, repeated mistakes). Standing
  instructions are a cached prompt prefix; German is wrapped in `⟦…⟧` so the UI renders it LTR and
  highlighted inside Derja. Per-student daily message/token quotas and a global monthly token
  budget; token usage stored per message.

### Security model

- Access token: 15-min HS256 JWT, kept **in memory** in the SPA (not localStorage).
- Refresh token: random 256-bit value in an `HttpOnly; Secure; SameSite=Strict` cookie limited to
  `/api/auth`; stored as SHA-256; rotated on every use; reuse revokes the whole token family.
- Passwords: BCrypt (cost 12); unknown emails take the same time as wrong passwords.
- The acting user always comes from the verified token (`CurrentUser`); `/api/student/**` has no id
  in the path. Staff endpoints require `TEACHER`/`ADMIN` twice (URL rule + `@PreAuthorize`).
- Validation on every request DTO; errors are RFC 9457 problem+json without internals.
- CORS allow-list; security headers (CSP `default-src 'none'` on the API, no-referrer, nosniff).
- Secrets only via environment / `.env` (git-ignored). Nothing secret is logged.

### Production checklist

`REFRESH_COOKIE_SECURE=true` (HTTPS), `SPRING_PROFILES_ACTIVE` **without** `dev` (no sample
content), strong `JWT_SECRET`, `API_DOCS_ENABLED=false`, `CORS_ALLOWED_ORIGINS` = your domain,
`FORWARD_HEADERS_STRATEGY=framework` only behind a trusted proxy, serve `frontend/dist` and `/api`
from the same origin.

---

## Content

The dev profile loads a **sample** A0/A1 course (5 lessons, all exercise types, vocabulary). Every
row is flagged `is_sample`, titles say "(exemple)", and the UI shows a "Contenu d'exemple" badge. It
is **not teacher-approved** and never loads in production. Real lessons are created by teachers in
`/admin` (draft → publish).

## Known limitations / next steps

- No password reset / email verification yet (needs an email provider).
- Placement is self-declared (A0/A1); an adaptive placement test is planned.
- Admin UI creates multiple-choice, true/false and fill-blank exercises; sentence order, matching,
  translation and free answers are available through the admin API.
- Free-text answers wait for review until an `AnswerEvaluator` is implemented.
- In-memory login rate limiter (fine for one API instance; move to DB/Redis to scale out).
- Tutor replies are request/response (no token streaming yet).
- Spring Boot 3.5's open-source support ended in June 2026; plan the upgrade to Boot 4.
- Landing page is client-rendered (prerendering for SEO is planned).
