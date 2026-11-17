# DeutschPath — Product, UX/UI & Design Master Plan

> Status: **Draft for approval** · No code written yet · 2026-11-17

---

## 0. Repository inspection — findings

| Check | Result |
|---|---|
| `Desktop/deutschpath` contents | **Empty.** Greenfield project, so there is no existing architecture to preserve. |
| Git | The folder is **not its own repo.** It sits inside a git repo rooted at `C:\Users\USER` (your whole home folder, with unrelated commits like "VERSION FINALE"). **Run `git init` inside `deutschpath/` before implementation** so DeutschPath gets a clean history. |
| Toolchain on machine | Node 24.21, Java 21 (OpenJDK LTS), Maven 3.9.9, PostgreSQL 17.5, Docker Desktop. The Angular CLI is not installed globally, so use `npx @angular/cli`. |

**Implication:** we pick a modern baseline: latest stable Angular (standalone components, signals, zoneless), Spring Boot 3.5+/4.x on Java 21, PostgreSQL 17, Maven.

---

## 1. Product architecture

### 1.1 Learning model (the core of the product)

```
Level (A0, A1, A2, B1, B2)
 └─ Module   (e.g. A1.2 "Mein Alltag")           ~ 2–3 weeks
     └─ Unit (e.g. "Uhrzeit & Termine")           ~ 3–5 lessons + checkpoint
         └─ Lesson (one clear objective, 15–25 min)
             ├─ 1. Warm-up        (2 min, review of due items)
             ├─ 2. Video          (4–8 min, with transcript + notes)
             ├─ 3. Guided practice (exercise set, 5–8 min)
             ├─ 4. AI teacher task (optional/recommended, 3–5 min)
             └─ 5. Mastery check  (≥ 80% to complete)
```

Each **Lesson** has: an objective ("You can tell the time and make appointments"), estimated duration, CEFR can-do tags, grammar topics, vocabulary set, skill weights (L/R/W/S).

**Lesson states:** `locked` → `available` → `in_progress` → `completed` → `mastered` (completed and later reviewed successfully). Unlock rule: the previous lesson is completed, or placement skipped it.

**Mastery engine:**
- Per **topic** (grammar point, vocab set) and per **skill** (Hören, Lesen, Schreiben, Sprechen, Grammatik, Wortschatz) a mastery score from 0 to 100, updated after every exercise attempt (weighted recency).
- Flashcards and revision use **FSRS** spaced repetition (modern, open algorithm, better than SM-2).
- Mistakes are tagged by error type (e.g. `akkusativ_article`, `verb_position_v2`, `separable_verb`) and feed the revision center and the AI teacher.

**Next Best Activity (NBA) engine.** A deterministic, explainable rule chain, so the student always sees one primary CTA:
1. Lesson in progress, so **Resume**
2. ≥ 10 reviews due, so **Daily revision (5 min)**
3. Failed mastery check, so **Remediation drill** on the weak topic
4. Otherwise **Next unlocked lesson**
5. End of unit, so **Unit checkpoint**

Every recommendation carries a "why" line ("Because you missed 4 Akkusativ questions yesterday").

### 1.2 System architecture

```
┌──────────────────────────── Angular SPA (SSR for marketing pages) ─────────────────────────┐
│  Marketing  │  Auth  │  Student app (shell)  │  Practice suites  │  Teacher/Admin console   │
└───────────────────────────────────────┬────────────────────────────────────────────────────┘
                                        │ REST (JSON) + SSE (AI streaming)
┌───────────────────────────── Spring Boot — modular monolith ──────────────────────────────┐
│ identity   curriculum   learning(progress)   assessment   practice(SRS)   ai-tutor        │
│ media      analytics    notifications        admin/cms    billing(later)                  │
└──────┬───────────────┬──────────────────┬───────────────────────┬──────────────────────────┘
       │               │                  │                       │
  PostgreSQL 17    Object storage     Video CDN (HLS)        External LLM API
  (+ pgvector)     (S3-compatible)    Bunny Stream / Mux     + TTS / STT providers
```

**Why a modular monolith:** one deployable, clean module boundaries (Spring Modulith enforces them), easy to split later. Microservices would be premature for this stage.

**Backend modules:**

| Module | Responsibility | Key entities |
|---|---|---|
| identity | Registration, login, JWT + refresh, Google sign-in, roles (STUDENT, TEACHER, ADMIN) | User, Role, RefreshToken |
| curriculum | Levels, modules, units, lessons, activities, versioned content | Level, Module, Unit, Lesson, Activity, ContentVersion |
| learning | Enrollment, lesson state, progress events, NBA engine, streaks, milestones | Enrollment, LessonProgress, ProgressEvent, Milestone |
| assessment | Placement test (adaptive), mastery checks, unit checkpoints, mock exams | Assessment, Item, Attempt, ItemResponse |
| practice | Exercise engine (types below), flashcards, FSRS scheduling, error tagging | Exercise, Card, ReviewLog, ErrorTag |
| ai-tutor | Context building, prompt templates, LLM gateway, streaming, quotas, safety, conversation memory | TutorSession, TutorMessage, PromptTemplate, UsageQuota |
| media | Video metadata, transcripts (VTT), signed URLs, image assets | Video, Transcript, Asset |
| analytics | Aggregates for student and teacher dashboards | Daily rollups (materialized views) |
| admin/cms | Content authoring, publishing workflow, cohorts, student monitoring | Draft, Review, Cohort |

**Exercise types (one engine, many renderers):** multiple choice, gap fill, word order (drag), matching, article picker (der/die/das color-coded), conjugation table, listening dictation, picture-word, sentence transformation, free writing (AI-graded), speaking (STT and AI feedback).

### 1.3 The AI teacher

- **Persona:** a warm Tunisian teacher (working name *"Ustedh Sami"* / *"Ustedha Lina"*, user-selectable). Explains in **natural Tunisian Derja**. German examples always stay German.
- **Progressive language ratio:** A0–A1 explanations ~90% Derja; A2 ~60%; B1 ~30%; B2 mostly German with Derja on request. This is driven by the student's level, with a student override.
- **Context injected server-side on every turn** (the frontend never builds prompts):
  - student level, goal, known vocabulary list, top 5 recurring error tags
  - current lesson objective, grammar topic, vocab set, transcript excerpt
  - activity in progress (e.g. the exercise the student just failed)
- **Modes:** Explain · Correct my sentence · Quiz me · Role-play (Sprechen) · Exam coach.
- **Guardrails:** stays on German learning, refuses off-topic politely, never gives answers to an active mastery check (it gives hints instead), daily quota per plan, cost logging per call.
- **Provider-agnostic gateway** (`LlmClient` interface) so the provider can be swapped. Responses stream over SSE.
- **Bidi text** is a first-class concern: Derja in Arabic script is RTL, German is LTR. Every message renders in segments with `dir="auto"` / `<bdi>`, and German is wrapped and highlighted (and tappable for TTS).

> ❓ **Decision needed:** Derja in **Arabic script** (`نفسرلك علاش...`), **Arabizi/Latin** (`nfasserlek 3lech...`), or a user toggle? Recommendation: a toggle, defaulting to Arabic script.

### 1.4 Interface languages

UI chrome in **French (default)**, **Derja/Arabic (RTL)** and **English**. French is the de facto academic language for Tunisian students, and French cognates are a teaching lever ("die Information = l'information").

---

## 2. Complete page structure (route map)

```
PUBLIC (SSR / prerendered)
/                         1  Landing
/pricing                     Pricing (later)
/login  /register         2  Auth  (+ /forgot-password, /verify-email)

ONBOARDING (auth required, no app shell)
/welcome                  3  Onboarding: goal → level guess → schedule → teacher persona
/placement                4  Placement assessment (adaptive, ~12 min, skippable for A0)
/placement/result            Result + recommended start point

STUDENT APP (shell: sidebar on desktop, bottom nav on mobile)
/app                      5  Dashboard ("Today")
/app/path                 6  Guided learning path (A0 to B2 map)
/app/levels/:level        7  Level overview
/app/modules/:moduleId    7  Module page (units, objectives, progress)
/app/lessons/:lessonId    8  Lesson player (video, notes, exercises, mastery check)
/app/tutor                9  AI teacher (free chat; also a side panel in the lesson player)
/app/practice                Practice hub (one recommended drill + 5 suites)
/app/practice/grammar    10  Grammar practice
/app/practice/vocabulary 11  Vocabulary & flashcards
/app/practice/listening  12  Listening practice
/app/practice/writing    13  Writing practice
/app/practice/speaking   14  Conversation practice
/app/progress            15  Progress & analytics
/app/revision            16  Revision center
/app/profile             17  Profile & settings (+ /app/settings/*)

TEACHER / ADMIN (separate shell, role-guarded, lazy-loaded)
/admin                   18  Overview (KPIs, at-risk students)
/admin/students(/:id)        Student list and detail
/admin/cohorts               Classes / cohorts
/admin/content               Curriculum tree editor
/admin/content/lessons/:id   Lesson editor (video upload, exercises, preview)
/admin/assessments           Item bank & placement tuning
/admin/ai                    Prompt templates, usage & cost, flagged conversations
```

**Navigation (student):** at most 5 primary items: **Today · Path · Practice · Progress · Tutor**. Revision is reached from Today and Practice, and the profile from the avatar. This follows the rule of never overwhelming students.

### Page content summaries

| # | Page | Key content and the single primary action |
|---|---|---|
| 1 | Landing | Editorial hero ("From *Marhba* to *Willkommen*."), animated path A0 to B2, AI teacher demo bubble in Derja, method in 3 steps, goal cards (Ausbildung, Studium, Pflege, Familiennachzug, Goethe exam), testimonials, FAQ. **CTA: Start free placement test** |
| 2 | Auth | Split layout: illustration and quote on the left, form on the right. Google sign-in, email + password, inline validation. |
| 3 | Onboarding | 4 steps with a progress bar: **Goal**, **Deadline & daily minutes** (10/20/30/45), **Self-assessed level**, **Pick your teacher**. Ends with a personalized plan preview ("B1 by June 2027 at 30 min/day"). |
| 4 | Placement | One question per screen, adaptive difficulty, mixed skills (audio items included), progress ring, "I don't know" button (no guessing pressure). The result shows CEFR per skill and the start lesson. |
| 5 | Dashboard | Greeting, a **hero "Next up" card** (NBA), today's goal ring, streak, due reviews, current module progress, weekly milestones, AI-teacher quick prompt. Nothing else above the fold. |
| 6 | Path | Vertical winding path (mobile) or horizontal level bands (desktop). Nodes show completed / in-progress / locked states, the current node pulses, checkpoints appear as flags, and level gates as milestones. |
| 7 | Level / Module | Header with objectives (CEFR can-dos), duration, progress. Unit accordion with lessons (state, duration, type icons). One "Continue" CTA. |
| 8 | Lesson player | Left/top: video (HLS, speed, subtitles DE/FR/AR, tap-word-to-translate transcript). Right/bottom: stepper (Video, Notes, Practice, AI task, Mastery). Notes are auto-generated key points plus the student's own notes (timestamped). AI teacher side drawer aware of the current step. |
| 9 | AI teacher | Chat with mode chips, context banner ("Lesson A1.2.3 — Uhrzeit"), German phrases highlighted and playable, "Save to flashcards", voice input, suggested follow-ups. |
| 10 | Grammar | Topic list ordered by weakness; drill session with instant explanations; color-coded gender and case system. |
| 11 | Vocabulary | Deck by lesson/theme, FSRS session, card flip, audio, example sentence, article color, "Again / Hard / Good / Easy". |
| 12 | Listening | Graded audio clips (Tunisian-relevant scenarios: Jobcenter, Arztpraxis, WG), comprehension questions, dictation mode, slow/normal toggle. |
| 13 | Writing | Prompt (exam-style: email, Forum post), word counter, submit for AI feedback: inline corrections, score per Goethe criteria, rewritten model answer, errors added to revision. |
| 14 | Conversation | Role-play scenarios with STT; transcript, pronunciation hints, fluency feedback; text fallback. |
| 15 | Progress | Level progress, skill radar, time studied, streak calendar, mastery per topic, milestone gallery, projected B1/B2 date. |
| 16 | Revision | "Today's review" (one CTA), weak topics, mistake notebook (own errors with corrections), saved phrases. |
| 17 | Profile | Avatar, goal and deadline, daily target, teacher persona, Derja script toggle, UI language, theme, notifications, privacy and data export. |
| 18 | Admin | KPI tiles, at-risk students (inactive or failing), content health (lessons with high failure rate), AI usage/cost, content CMS. |

---

## 3. User journeys

### J1 — New student, first session (target: first lesson completed in < 20 min)
```
Landing → "Start free placement" → Register (Google 1-tap) → Onboarding (4 steps, ~90 s)
→ Placement (~12 min, or "I'm a total beginner" skips to A0)
→ Result celebration + plan preview → Dashboard with "Next up: Lesson 1"
→ Lesson player → mastery check passed → milestone animation "First lesson ✓"
→ Prompt: "Come back tomorrow, your first review is scheduled"
```

### J2 — Daily returning student (target: one tap to resume)
```
Open app → Dashboard → hero card "Resume: Trennbare Verben (8 min left)" or "Daily revision (5 min)"
→ complete → next card appears → daily goal ring fills → streak +1
```

### J3 — Stuck on a concept
```
Fails exercise twice → inline hint → "Ask Ustedh Sami" button
→ AI drawer opens pre-loaded with the exercise and the error
→ explanation in Derja + 2 mini examples → "Try a similar question" → back to exercise
→ error tag logged → appears in Revision tomorrow
```

### J4 — Failed mastery check
```
Score 65% → not a dead end: "You're close. 3 quick drills on Akkusativ, then retry"
→ remediation drill → retry → pass → lesson completed (state persists)
```

### J5 — Goal-driven learner (e.g. Goethe B1 for an Ausbildung)
```
Onboarding goal = Ausbildung + deadline → plan pacing per week
→ Dashboard shows "On track / 3 days behind" → B1 module ends with a mock exam
→ Writing/Speaking practice uses exam formats
```

### J6 — Teacher / admin
```
Login (TEACHER) → /admin overview → spots "Lesson A2.1.4: 48% fail rate"
→ opens lesson editor → adjusts exercises, publishes new version
→ checks at-risk cohort → sends nudge notification
```

### J7 — Settings & theme
```
Avatar → Profile → switch dark mode / UI language Arabic (RTL flips layout) / Derja script
```

---

## 4. Design system — "Jasmin & Tinte"

### 4.1 Brand idea
**A bridge between the Mediterranean and Germany.** Avoid the German-flag cliché. The identity draws on Sidi Bou Said blue, warm jasmine paper, saffron sunlight (which echoes German gold) and deep ink. It should feel like a premium editorial school, not a gamified toy.

### 4.2 Color tokens

| Token | Light | Dark | Use |
|---|---|---|---|
| `--ink` (bg-strong / text) | `#0F1530` | `#EEF0F8` | Primary text, dark surfaces |
| `--paper` (bg) | `#FBF8F2` (jasmine) | `#0B1024` | Page background |
| `--surface` | `#FFFFFF` | `#131A36` | Cards |
| `--surface-2` | `#F3EEE4` | `#1A2246` | Sunken areas, inputs |
| `--primary` (Sidi Bou Said) | `#1B5FD9` | `#5B8CFF` | CTAs, links, active nav |
| `--primary-ink` | `#FFFFFF` | `#0B1024` | Text on primary |
| `--accent` (Saffron) | `#F2A93B` | `#FFC163` | Highlights, streaks, in-progress |
| `--terracotta` | `#D4603A` | `#FF8A64` | Warnings, "Die" gender, errors-soft |
| `--olive` (success) | `#2F8F5B` | `#4CC38A` | Completed, correct |
| `--danger` | `#C8333A` | `#FF6B70` | Destructive / wrong |
| `--muted` | `#6B7088` | `#8E94B0` | Secondary text, locked |
| `--line` | `#E6E0D3` | `#252E55` | Borders |

**Signature gradient (hero, milestones):** `linear-gradient(135deg, #1B5FD9 0%, #5A3FD1 55%, #F2A93B 120%)`, i.e. Mediterranean blue to dusk violet to saffron.

**Learning-state colors (consistent everywhere):** completed = olive + check, in-progress = saffron + partial ring, available = primary outline, locked = muted + lock icon at 50% opacity. Color is never the only signal: an icon and a label always accompany it.

**German gender colors** (used in vocab and grammar, toggleable for color-blind users with patterns): **der** blue `#1B5FD9`, **die** terracotta `#D4603A`, **das** olive `#2F8F5B`, plural violet `#7A4FD6`.

All text/background pairs target **WCAG AA** (4.5:1 body, 3:1 large text). Saffron is used only as a fill with ink text, never as text on paper.

### 4.3 Typography

| Role | Font | Notes |
|---|---|---|
| Display / editorial | **Fraunces** (variable, opsz + soft) | Large headlines, lesson titles, milestones |
| UI / body (Latin) | **Inter** (variable) or **Plus Jakarta Sans** | Excellent umlaut/ß rendering; tabular numbers for stats |
| Arabic / Derja | **IBM Plex Sans Arabic** (or **Readex Pro**) | Matched x-height with the Latin UI font |
| German example sentences | Display font italic or a highlight chip | Makes German visually distinct inside Derja text |

All fonts are open-source (OFL), self-hosted and subset.

**Type scale** (fluid with `clamp()`, ratio ~1.25):
`display-xl 64–96px` · `display 48–64` · `h1 36–44` · `h2 28–32` · `h3 22–24` · `title 18` · `body 16` · `small 14` · `caption 12`. Arabic body gets `line-height: 1.8` (vs 1.6 Latin).

### 4.4 Spacing, shape, elevation
- **Spacing:** 4px base; tokens `1–24` (4 to 96px). Section rhythm on marketing pages is 96–160px.
- **Radius:** `sm 8` · `md 12` · `lg 20` (cards) · `xl 28` (hero cards, modals) · `full` (pills, avatars).
- **Elevation:** 3 soft, warm-tinted shadow levels; in dark mode, elevation comes from surface lightness and a 1px inner border instead of shadows.
- **Glass:** only on (a) the sticky top bar, (b) the hero "Next up" card over the gradient, (c) the AI drawer header. `backdrop-filter: blur(16px)` with a solid fallback.
- **Grain:** a subtle SVG noise overlay (2–3% opacity) on gradients for a premium print feel.
- **Iconography:** **Lucide** (consistent 1.75px stroke) plus a small custom set (der/die/das, Hören/Sprechen/Lesen/Schreiben, checkpoint flag).

### 4.5 Theming & direction
- Tokens are CSS custom properties on `:root` and `[data-theme="dark"]`, defaulting to the system preference, with a user override saved to the profile.
- RTL: logical CSS properties only (`margin-inline-start`, `padding-inline`); `dir` is set on `<html>` by the language service.

### 4.6 Breakpoints
`sm 640` (large phone) · `md 768` (tablet portrait) · `lg 1024` (tablet landscape / small laptop) · `xl 1280` · `2xl 1536`. Mobile-first. Content max-width is 1200px; reading width for lesson notes is 68ch.

---

## 5. Component hierarchy

**Approach:** **Angular CDK** (a11y, overlay, drag-drop, portals) + **Tailwind CSS v4** mapped to our tokens + our own component library (`dp-*`). No Angular Material visuals, so the identity stays distinctive.

```
frontend/src/app/
├─ core/            auth, http interceptors, guards, i18n, theme, analytics, error handling
├─ design-system/   (pure presentational, no services)
│   ├─ foundations/   tokens.css, typography.css, motion.css
│   ├─ atoms/         dp-button, dp-icon, dp-badge, dp-chip, dp-avatar, dp-input, dp-textarea,
│   │                 dp-checkbox, dp-radio, dp-switch, dp-tooltip, dp-skeleton, dp-kbd,
│   │                 dp-gender-tag (der/die/das), dp-level-badge (A0–B2)
│   ├─ molecules/     dp-card, dp-progress-ring, dp-progress-bar, dp-stat-tile, dp-stepper,
│   │                 dp-tabs, dp-segmented, dp-empty-state, dp-toast, dp-modal, dp-drawer,
│   │                 dp-audio-button, dp-lesson-state-icon, dp-streak-flame, dp-search
│   └─ organisms/     dp-app-shell (sidebar / bottom-nav / top-bar), dp-next-up-card,
│                     dp-lesson-row, dp-unit-accordion, dp-path-map + dp-path-node,
│                     dp-milestone-celebration, dp-skill-radar, dp-heatmap-calendar,
│                     dp-chat-thread + dp-chat-message (bidi segments) + dp-chat-composer,
│                     dp-video-player (HLS + transcript sync), dp-flashcard
├─ features/        (lazy-loaded routes; smart containers + signal stores)
│   ├─ marketing/     landing, pricing
│   ├─ auth/          login, register, forgot, verify
│   ├─ onboarding/    welcome-steps, placement, placement-result
│   ├─ dashboard/
│   ├─ path/          path-map, level, module
│   ├─ lesson/        lesson-player, notes-panel, lesson-stepper, mastery-check
│   ├─ exercises/     exercise-host + one renderer per type (mcq, gap-fill, word-order, …)
│   ├─ tutor/         tutor-page, tutor-drawer, tutor-store (SSE)
│   ├─ practice/      hub, grammar, vocabulary, listening, writing, speaking
│   ├─ progress/
│   ├─ revision/
│   ├─ profile/
│   └─ admin/         overview, students, cohorts, content-editor, assessments, ai-console
└─ shared/          pipes (cefr, duration), directives (bidi, autofocus), utils
```

**State:** Angular **signals** + **NgRx SignalStore** per feature (progress, lesson, tutor). HTTP via typed clients generated from the backend **OpenAPI** spec (one source of truth).

**Key composite: Lesson player**
```
LessonPlayerPage
├─ LessonHeader (title, objective, duration, level badge, exit)
├─ LessonStepper (Video · Notes · Practice · AI task · Mastery)
├─ StepOutlet
│   ├─ VideoStep → dp-video-player + TranscriptPanel (tap-to-translate) + NotesPanel
│   ├─ PracticeStep → ExerciseHost → <renderer by type> → FeedbackSheet
│   ├─ AiTaskStep → TutorThread (lesson-scoped)
│   └─ MasteryStep → MasteryCheck → ResultScreen → dp-milestone-celebration
└─ TutorDrawer (always available, context = current step)
```

---

## 6. Animation strategy

**Principle:** motion explains state changes and rewards progress. It never decorates idle screens. Everything respects `prefers-reduced-motion` (it falls back to fades or none).

| Layer | Tooling | Used for |
|---|---|---|
| Route transitions | Angular Router `withViewTransitions()` (native View Transitions API) | Cross-fade + shared-element morphs (path node expanding into a lesson header, card into a page) |
| Enter/leave | Angular's native `animate.enter` / `animate.leave` with CSS keyframes (the modern replacement for the deprecated `@angular/animations` package) | Lists, toasts, drawers, feedback sheets |
| Micro-interactions | CSS transitions on tokens | Buttons (press scale 0.97), card hover lift, toggles, input focus |
| Progress | SVG stroke-dashoffset + CSS | Progress rings, bars, path line drawing, counters (number tween) |
| Celebrations | **dotLottie** (lightweight) | Lesson complete, level-up, streak milestones: short (≤ 2.5 s), skippable, one per event |
| Landing hero | **GSAP** + ScrollTrigger (marketing route only, lazy) | Hero path drawing, parallax illustration layers, scroll-told "method" section |
| Scroll reveals | CSS scroll-driven animations (`animation-timeline: view()`) with an IntersectionObserver fallback | Section reveals on marketing pages |

**Motion tokens:**
`--dur-fast 120ms` (hover/press) · `--dur-base 220ms` (UI) · `--dur-slow 420ms` (page / drawer) · `--dur-celebrate 1200–2500ms`
`--ease-out cubic-bezier(.2,.8,.2,1)` · `--ease-spring cubic-bezier(.34,1.56,.64,1)` (success pops only).

**Signature moments (the WOW, kept tasteful):**
1. **Hero:** the A0 to B2 path draws itself across a Tunis to Berlin skyline illustration; the AI teacher bubble types a Derja sentence that morphs into German.
2. **Correct answer:** the option pulses olive, a +XP chip floats up, haptic tick on mobile.
3. **Lesson complete:** the progress ring closes, confetti in brand colors (subtle), the next node on the path unlocks with a key-turn animation.
4. **Level up (A1 to A2):** a full-screen editorial moment with a large Fraunces headline, certificate-style card, and a share option.
5. **Dashboard load:** staggered card entrance (40ms stagger, max 6 items).

Budget: no animation blocks interaction, nothing above 60fps cost (animate only `transform`/`opacity`), and Lottie/GSAP are lazy-loaded.

---

## 7. Image & illustration strategy

**Rule: no generic placeholders, no unlicensed images, one coherent visual language.**

### 7.1 Illustration system (primary visual language)
- **Style:** editorial flat illustration with soft grain, the brand palette only, slightly geometric shapes inspired by Tunisian tile patterns (zellige / Sidi Bou Said doors) meeting German architectural lines (Altbau windows, U-Bahn signage).
- **Cast:** 4–6 recurring diverse Tunisian student characters plus the teacher personas, used in onboarding, empty states and milestones.
- **Inventory needed (v1, ~35 assets):**
  - Hero scene (layered SVG for parallax: Tunis medina to Berlin skyline, connected by the path)
  - 5 goal illustrations (Ausbildung, Studium, Pflege, Familiennachzug, Exam)
  - 5 level emblems A0–B2 (badge style)
  - 6 skill icons (spot illustrations)
  - 8 empty states (no reviews due, chat empty, offline, 404, …)
  - 6 milestone/celebration scenes
  - 2 teacher persona portraits (illustrated, *not* photoreal: honest about being AI)
  - Auth and onboarding side illustrations
- **Production:** commission one illustrator (Tunisian illustrator recommended for authenticity) with a style guide derived from this document. Deliverables as **SVG** (optimized with SVGO) and Lottie JSON for animated ones. If AI-assisted generation is used for drafts, final assets must be redrawn or vectorized, and licensing confirmed for commercial use.

### 7.2 Photography (secondary, for context and emotion)
- Use on the landing page (testimonials, "life in Germany" strip) and listening-practice scenario covers only.
- **Sources (in order of preference):** (1) own photoshoot with real Tunisian students (consent forms), (2) Unsplash / Pexels (license allows commercial use; keep a credits log in `docs/asset-licenses.md`), (3) paid stock (Adobe Stock) for specific scenes.
- **Treatment:** consistent grading (warm highlights, slightly lifted blacks) plus an optional duotone in brand colors so mixed sources feel unified.

### 7.3 Delivery & performance
- Formats: **AVIF to WebP to JPEG** fallback; SVG for illustrations.
- Angular **`NgOptimizedImage`** (`ngSrc`, `priority` for the hero LCP image, automatic `srcset`) with an image CDN loader.
- Max hero weight 180 KB; lazy-load below the fold; blur-up placeholders (tiny LQIP).
- Every image has meaningful `alt` text (in the current UI language); decorative ones get `alt=""`.

---

## 8. Implementation roadmap

Estimates assume 1 full-stack developer + AI assistance; the illustrator works in parallel from Phase 1.

| Phase | Scope | Exit criteria | Est. |
|---|---|---|---|
| **0. Foundations** | `git init`; monorepo (`frontend/`, `backend/`, `infra/docker-compose.yml` with Postgres); Angular app (SSR, zoneless, Tailwind, ESLint, Prettier); Spring Boot (Modulith, Flyway, OpenAPI, Testcontainers); CI; **design tokens + core atoms/molecules**; theme + i18n + RTL scaffolding | Storybook-style component gallery page in light/dark/RTL | 1–1.5 wk |
| **1. Identity & onboarding** | Register/login (JWT + refresh, Google), onboarding flow, profile basics | New user can register and finish onboarding | 1 wk |
| **2. Curriculum & core loop (MVP heart)** | Curriculum schema + seed A0/A1 content (≥ 2 modules); path page; module page; **lesson player** (video HLS, transcript, notes); exercise engine with 5 core types; mastery check; progress persistence; NBA engine; **dashboard** | A student can follow the path and complete lessons with state saved; locked/in-progress/completed are correct | 3 wk |
| **3. Placement** | Item bank, adaptive placement, result page, path start-point assignment | Placement places a test user within ±1 sub-level | 1 wk |
| **4. AI teacher** | LLM gateway, context builder, prompt templates (Derja ratio by level), SSE streaming, chat page + lesson drawer, bidi rendering, quotas, "save to flashcards" | Teacher answers in Derja and references the current lesson; refuses to solve mastery checks | 2 wk |
| **5. Practice suites & revision** | Vocabulary/FSRS flashcards, grammar drills, listening, writing (AI-graded), revision center + mistake notebook; speaking (STT) last | Due reviews scheduled correctly; writing feedback stored | 3 wk |
| **6. Progress & analytics** | Progress page (radar, heatmap, mastery per topic, projection), milestones and celebrations | Analytics match the raw event log | 1 wk |
| **7. Landing & polish** | Landing page with hero animation, final illustrations, view transitions, Lottie moments, performance (Lighthouse ≥ 90), a11y audit | WOW review sign-off; Core Web Vitals green | 1.5 wk |
| **8. Teacher/Admin** | Admin shell, student monitoring, content CMS + lesson editor, AI usage console | Teacher can author and publish a lesson end-to-end | 2 wk |
| **Later** | Payments (local: Konnect / Flouci / D17 + card), PWA/offline reviews, push notifications, cohorts/classes, A2–B2 content scale-up, mobile app | — | — |

**Total to a polished MVP (Phases 0–7): ~14–16 weeks.** Admin can move before Phase 7 if content authoring by teachers is needed early.

**Content is the critical path:** the platform needs scripted videos, exercises and vocabulary per lesson. Recommend defining a **lesson content template** (JSON/YAML) in Phase 2 so content production can run in parallel with development.

---

## 9. Decisions needed before implementation

1. **Derja script:** Arabic script, Arabizi, or toggle? *(rec: toggle, default Arabic)*
2. **UI default language:** French? *(rec: French, with Arabic and English)*
3. **LLM provider** and monthly AI budget per student (drives quotas).
4. **Video hosting:** Bunny Stream (cheap, simple) vs Mux (better analytics). *(rec: Bunny Stream for cost)*
5. **Do you already have course content** (videos, scripts), or should the MVP ship with seed A0–A1 content we author?
6. **Teacher persona names** and whether students can choose a male or female voice.
7. **Brand palette & fonts:** approve "Jasmin & Tinte" as proposed, or request alternatives.
8. **Admin timing:** keep it in Phase 8, or move it earlier for content authoring?
