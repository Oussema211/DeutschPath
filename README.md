# DeutschPath

[![CI](https://github.com/Oussema211/DeutschPath/actions/workflows/ci.yml/badge.svg)](https://github.com/Oussema211/DeutschPath/actions/workflows/ci.yml)

A guided German school for Tunisian learners (A0 → B2): structured lessons, server-graded
exercises and lesson checks, spaced-repetition vocabulary, persistent progress, and an AI teacher
that explains in Tunisian Derja.

| Part | Stack |
|---|---|
| Frontend | Angular 22 (standalone, zoneless, signals), Tailwind v4, Angular CDK — `frontend/` |
| Backend | Spring Boot 3.5 (Java 21) modular monolith, Spring Security (JWT), JPA, Flyway — `backend/` |
| Database | PostgreSQL 17 (Docker Compose) |
| AI | Google Gemini (Interactions, Live, TTS) behind provider-independent ports (`LlmClient`, `StructuredAi`); optional Anthropic Claude adapter for the tutor |

| Document | Content |
|---|---|
| [`docs/RAPPORT.md`](docs/RAPPORT.md) · [PDF](docs/RAPPORT.pdf) | Technical report (FR): architecture, frameworks, AI models, **all prompts**, AI safety rules, how generative AI was used across the development cycle |
| [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) | Render blueprint and Docker Compose deployment, production checklist |
| [`docs/DEMO.md`](docs/DEMO.md) | 15-minute demo script and likely questions |
| [`docs/MASTER_PLAN.md`](docs/MASTER_PLAN.md) | Original product / UX / design plan |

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

**Full stack in containers:** `docker compose --profile app up -d --build` (DB + API + nginx web on
http://localhost:8080, see [Production web container](#production-web-container)).

### Sign-in options: Google, email codes, password reset

Students can sign up or in with **email + password**, **Sign in with Google**, or a **6-digit code
sent by email** (passwordless). Forgotten passwords are reset through an emailed link.

- **Google:** create an OAuth client ID (type *Web application*, authorized JavaScript origin
  `http://localhost:4200` plus your production origin) and set `GOOGLE_CLIENT_ID`. No client secret
  is needed: the API verifies Google's ID token (signature, issuer, audience, expiry, verified
  email). The button stays hidden while the variable is empty.
- **Email:** set `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` and a verified
  `MAIL_FROM` (Brevo, Resend, SendGrid, Gmail app password…). Without SMTP the emails are printed in
  the API log. In the `dev` profile the last code is also available at
  `GET /api/auth/dev/latest-code?email=…`. That endpoint returns 404 outside `dev`/`test`.
- Emails follow the student's interface language (fr / en / ar).

Hardening: link tokens are 256-bit and stored hashed; a code is only accepted together with its
email, and 5 wrong codes lock that address for 15 minutes; one email of each kind per minute per
account, and 10 per client IP per 15 minutes; responses never reveal whether an address has an
account; a password reset or change signs out every other session and sends a security notice. If
Google sign-in claims an address that someone registered earlier but never verified, that unverified
password and its sessions are revoked (prevents account pre-hijacking).

### AI learning features (Google Gemini)

Set `GEMINI_API_KEY` in `.env` (from [Google AI Studio](https://aistudio.google.com)) and restart
the API. Everything else works without it; AI screens then say they are unavailable.

| Feature | Where | AI call | Notes |
|---|---|---|---|
| AI teacher | `/app/tutor` | Gemini chat (streaming) | Uses the student's level, lesson, skill scores and repeated mistakes |
| Writing coach | `/app/practice/writing` | 1 per text (cached) | Fixed 0–5 rubric (grammar, vocabulary, spelling, structure, task); the score is computed by the server; corrections whose "original" is not in the text are discarded |
| Speaking coach | `/app/practice/speaking` | 1 per recording | The browser records and converts to 16 kHz mono WAV; Gemini listens to the real audio; the audio is never stored; unusable recordings get no score |
| AI grading | lesson exercises | only for free answers / non-exact translations | Graded only against the teacher's rubric, sample or accepted answers; no key means teacher review; low confidence means no verdict; cached per answer |
| Practice generator | `/app/practice/drill` | only when no unused stored set exists | Sets are validated, stored and **reused across students**; answer keys never reach the browser; grading is deterministic; 2 reports withdraw a set |
| Placement test | `/app/placement` | 0 (optional writing sample: 1) | Adaptive item bank A1–B2 (grammar, vocabulary, reading, listening); the AI writing estimate is shown separately and never changes the overall level |

**Cost controls:** per-student daily quotas per feature, a daily token cap per student, a
platform-wide monthly token budget (tutor included), output-token limits on every call, bounded
retries (2, only on 429/5xx/network errors), a response cache and shared practice sets. Teachers and
admins see usage and estimated cost at `/admin/ai`. Admins can verify the key there with one ~100-token
call ("Test connection").

**Privacy:** before anything reaches a provider, `PiiRedactor` masks email addresses, IBANs and
long digit runs (phone, card, ID numbers) at the single provider boundary (`TutorConfig.chatView`,
`AiConfig.structuredView`, the Live session setup), and the tutor only receives the student's first
name. Every Gemini request is sent with `store: false`, prompts and student text are never
logged, and recordings are discarded after analysis. Writing history, cached answers and tutor
conversations are deleted after `AI_RETENTION_DAYS` (180). On Gemini's **free tier** Google may use
requests to improve its products, so use a paid key in production.

### Study time, quick search and sources

- **Study time** (`/api/student/study-time`, table `study_time_daily`): the browser reports active
  seconds on learning pages (lessons, practice, games, revision, placement, AI teacher). It stops
  after 2 minutes without activity, or 10 when an embedded video has the focus. The server never
  credits more than the real time elapsed since the previous report, so two open tabs count once.
  Days follow Africa/Tunis. The dashboard and progress page compare it with the daily goal.
- **Quick search** (Ctrl/⌘ K, `/api/student/search`): pages, lessons, course words (German, French,
  Arabic, English; accents optional) and external sources. Words need an active trial or subscription.
- **Sources** (`/app/library`): external sites listed in
  `frontend/src/app/features/library/sources.ts`. Open each link before adding it and recheck the
  list from time to time. Saved sources are kept on the device only.

### One free Gemini key for all students

`GEMINI_FREE_TIER=true` (default) shares one free key (`ai/GeminiQuota`):

- at most 450 requests a day and 12 a minute per Lite model, 18 a day for the stronger tutor model
  and for the server voice. When those run out, the Lite model and the browser's voice take over.
- each student gets a fair share of the day, smaller when more students are active (at least 3), and
  never more than 30 tutor messages, 4 writings, 4 recordings, 3 practice sets and 5 minutes of live call.
- Google does not publish its free limits. Compare the numbers with AI Studio > Rate limits; if Google
  refuses earlier, the app pauses that model by itself. `/admin/ai` shows today's use.

With billing enabled, set `GEMINI_FREE_TIER=false` and raise the per-student limits. The per-minute
count is kept in memory, so run one API instance.

### Privacy, account and install

- `/privacy` and `/terms` (text in `frontend/src/app/features/legal/legal-text.ts`, three languages).
  Set `SUPPORT_PHONE` and/or `SUPPORT_EMAIL` to show a contact (also on the home and subscription pages). Have the text reviewed before a public launch, and
  update it when stored data or providers change.
- **Download my data** (`GET /api/student/export`) lists its columns explicitly: add new personal
  tables there. **Delete my account** (`POST /api/auth/delete-account`) removes the student and every
  linked row, payments included; staff accounts are refused.
- **Sessions:** refresh tokens rotate. The previous token is accepted for 30 more seconds, so a reload
  during a refresh does not sign the student out. Later reuse, or signing out, revokes the whole family.
- **Install:** `public/sw.js` makes the site installable and shows `offline.html` without a network.
  It never caches the app or API answers.

### Anthropic instead of Gemini for the tutor (optional)

With `GEMINI_API_KEY` set, the tutor uses Gemini. To use Claude for the tutor chat instead:

```dotenv
TUTOR_PROVIDER=anthropic
TUTOR_API_KEY=sk-ant-...
# TUTOR_MODEL=claude-opus-5-5     # default; claude-sonnet-5-5 / claude-haiku-5-5 cost less
# TUTOR_EFFORT=low                # conversational tutoring; raise only if quality needs it
# TUTOR_DAILY_MESSAGE_LIMIT=30  TUTOR_DAILY_TOKEN_LIMIT=60000  TUTOR_MONTHLY_TOKEN_BUDGET=5000000
```

### Talking to the AI teacher (voice)

The tutor page has a **voice mode**: the student speaks (Derja, French or German), the reply is
streamed token by token and each sentence is spoken as soon as it is complete, then the
microphone reopens — a hands-free conversation. German (marked `⟦…⟧` by the model) is spoken with a
German voice. Speech recognition uses the browser (Chrome, Edge, Safari; Firefox can still play
replies). Every reply also has a *Listen* button.

Without configuration replies use the browser's voices (free; Edge's neural `ar-TN` voices are the
best). For a natural, consistent voice add one provider:

```dotenv
VOICE_PROVIDER=elevenlabs      # or openai
VOICE_API_KEY=...
# VOICE_ID=...                 # optional: ElevenLabs voice id / OpenAI voice name
```

Endpoints: `POST /api/tutor/conversations/{id}/messages/stream` (NDJSON: `delta`… then `done`),
`POST /api/tutor/speech` (MP3, per-student daily character budget).

---

## Tests

```bash
cd backend  && mvn test                         # 211 tests: unit + integration on a real PostgreSQL (Testcontainers; Docker must run)
cd frontend && pnpm exec ng test --watch=false  # 66 unit/component tests (Vitest)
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
failure handling of the tutor (fake LLM, no network), personal data masked before any AI provider call
(`PiiRedactorTest`, `*PrivacyBoundaryTest`), migrations from a clean database. GitHub Actions runs
the backend suite, the frontend tests + production build and both Docker image builds on every push
(`.github/workflows/ci.yml`).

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
├─ tutor/         LlmClient port, Gemini/Anthropic adapters, context builder, voice, live calls, memory
├─ ai/            StructuredAi port, AiGateway, writing/speaking coaches, AI grading, practice, placement
├─ billing/       trial, subscriptions, manual payment review
├─ certificate/   level certificates + public verification
├─ notification/  in-app notifications
├─ dashboard/     read models: dashboard, progress analytics, revision
├─ admin/         staff review of students
└─ common/        security config, error handling (problem+json), properties, privacy (PII redaction)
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
`FORWARD_HEADERS_STRATEGY=native` behind the web proxy (Tomcat then trusts `X-Forwarded-For` only
from private-network proxies, so per-IP rate limits see real clients; never expose the API port
publicly in that mode), serve `frontend/dist` and `/api` from the same origin, terminate TLS in
front of the `web` container and then enable the HSTS line in `frontend/nginx.conf`.

### Production web container

`docker compose --profile app up -d --build` starts PostgreSQL, the API and **`web`**: nginx serving
the Angular build on `http://localhost:8080` (`WEB_PORT`) and proxying `/api` to the API. It sets:

- **Security headers**: a strict Content-Security-Policy (self + Google Identity Services +
  YouTube/Vimeo embeds; no inline scripts), `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`,
  `Permissions-Policy` (microphone for the speaking coach only).
- **Caching**: hashed JS/CSS cached for a year, photos for a week, `index.html` never cached (so a
  deploy never leaves users on stale chunk names).
- gzip, SPA fallback, unbuffered `/api` (streamed tutor answers), a `/healthz` probe, non-root user.

Because of the CSP, the theme bootstrap lives in `public/boot.js` (not inline) and Angular's
critical-CSS inlining (which relies on an inline `onload` handler) is disabled in `angular.json`.

### Design assets

Photos in `frontend/public/images` are self-hosted WebP (Unsplash License, see `CREDITS.md`), each
with an 800 px `-sm` variant used through `srcset`. Icons, the web manifest and the Open Graph cover
are in `frontend/public`. Scroll animations use the `dpReveal` directive (`shared/reveal.ts`); all
motion is disabled for users who ask for reduced motion.

---

## Content

The official course **"Allemand de A0 à B2"** is a versioned content pack in
`backend/src/main/resources/content` (format: `content/README.md`), imported at every API start in
all environments (`CONTENT_IMPORT_ENABLED`). Current pack: **114 lessons + 5 level exams**
(A0: 17, A1: 25, A2: 24, B1: 24, B2: 24 lessons), every text in French, English and Tunisian Derja,
1,189 exercises, 946 vocabulary words, embedded YouTube lessons (privacy-enhanced embeds, checked
with YouTube oEmbed). Each level exam lives in its own `level-<cefr>-9.json` file so it always stays last.

- Ids are derived from the slug path, so editing a lesson updates it in place and never loses
  student progress. **Never rename a published slug.**
- Lessons unlock strictly in order; the last lesson of each level is the level **exam** (`kind:
  EXAM`, 70 % to pass).
- `ContentPackTest` fails the build if a lesson misses a translation or an exercise is not
  answerable (blank/answer mismatch, bad option index…).
- The material was written to CEFR descriptors but has **not yet been reviewed by a certified
  German teacher**; have it reviewed before marketing it as such. The YouTube videos belong to their
  channels and can disappear; replace any of them from `/admin` or in the pack.

Tests (and only tests) still load the small `db/seed-dev` sample course; `V8` removes it from
existing dev databases.

## Languages

The student's language (French, English or Tunisian Derja) is chosen on the landing page or in the
app top bar, stored on the account (`ui_locale`) at sign-up and on every change, and restored at
every login on any device. The SPA sends it as `X-DP-Lang`; the API returns lesson content,
exercises, corrections and notifications in it (French fallback), and the AI teacher and coaches
explain in it.

## Subscription (free trial + Flouci / D17)

- Every account gets a **7-day free trial** (`BILLING_TRIAL_DAYS`), then **49 TND / month**
  (`BILLING_PRICE_MILLIMES=49000`).
- The student pays by Flouci or D17 to the accounts in `PAYMENT_FLOUCI_ACCOUNT` /
  `PAYMENT_D17_ACCOUNT` (+ `_HOLDER` names), then uploads the screenshot on `/app/subscription`
  (JPEG/PNG/WebP ≤ 5 MB, checked by content, stored in the database).
- Admins get a notification (and an email when SMTP is configured) and review it on
  `/admin/payments`: **approve** extends access by the paid months from the later of today / the
  current end date (remaining trial days are kept); **reject** requires a note shown to the student.
  `POST /api/admin/billing/students/{id}/grant` gives free days. Money decisions are ADMIN-only.
- Without access, the server answers `402 SUBSCRIPTION_REQUIRED` for lessons, exercises, lesson
  checks, exams and all AI features; the account, progress, revision of learned words and the
  payment page stay available. Staff accounts always have access.

## Certificates

Passing a level exam issues a **DeutschPath certificate** for that level (`/app/certificates`,
printable A4 / PDF) with a 10-character code. Anyone can check it at `/verify/CODE` (public
`GET /api/public/certificates/{code}`). The certificate states that it is a school completion
certificate aligned with the CEFR and **not** an official Goethe / telc / ÖSD certificate.

## Known limitations / next steps

- Admin UI creates multiple-choice, true/false and fill-blank exercises; sentence order, matching,
  translation and free answers are available through the admin API.
- AI pronunciation feedback is an estimate from Gemini's audio understanding, not a calibrated
  phoneme-level scorer. Listening items in the placement test use the device's German voice, so
  their text is visible in the network payload.
- The placement item bank (32 items) and the generated practice sets are not yet teacher-reviewed.
  Generated sets are labelled "AI-generated" and can be reported.
- AI grading of lesson answers runs inside the answer's database transaction (bounded by the
  provider timeout).
- In-memory login rate limiter (fine for one API instance; move to DB/Redis to scale out).
- Spring Boot 3.5's open-source support ended in June 2026; plan the upgrade to Boot 4.
- Landing page is client-rendered (prerendering for SEO is planned).
- Payments are verified manually from screenshots; automatic Flouci merchant API integration
  (instant activation) needs a Flouci merchant account.
- `gemini-2.5-*` models are closed to new API keys: the defaults are `gemini-3.5-flash-lite`
  (main) and `gemini-3.1-flash-lite` (grading).
