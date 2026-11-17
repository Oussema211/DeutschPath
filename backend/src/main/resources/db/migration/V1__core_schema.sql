-- =====================================================================================
-- DeutschPath core schema (production). Development sample content lives separately in
-- db/seed-dev and is only applied with the `dev` (or `test`) profile.
--
-- Conventions
--   * UUID primary keys (gen_random_uuid, PostgreSQL 13+): no guessable sequential ids in URLs.
--   * timestamptz everywhere, stored in UTC.
--   * Student-owned rows always carry user_id and are deleted with the user (ON DELETE CASCADE).
--   * Curriculum rows carry a publication status; students only ever see PUBLISHED content.
--   * is_sample = true marks development/sample content that is NOT teacher-approved.
-- =====================================================================================

-- ---------------------------------------------------------------- identity ----------
CREATE TABLE roles (
    id   SMALLINT PRIMARY KEY,
    name VARCHAR(32) NOT NULL UNIQUE
);
INSERT INTO roles (id, name) VALUES (1, 'STUDENT'), (2, 'TEACHER'), (3, 'ADMIN');

CREATE TABLE users (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_login_at  TIMESTAMPTZ,
    CONSTRAINT users_email_format CHECK (position('@' IN email) > 1)
);
CREATE UNIQUE INDEX users_email_lower_uq ON users (lower(email));

CREATE TABLE user_roles (
    user_id UUID     NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id SMALLINT NOT NULL REFERENCES roles (id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash     CHAR(64)    NOT NULL UNIQUE,            -- SHA-256 hex; raw token never stored
    family_id      UUID        NOT NULL,                   -- rotation chain, revoked together on reuse
    expires_at     TIMESTAMPTZ NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at     TIMESTAMPTZ,
    replaced_by_id UUID REFERENCES refresh_tokens (id) ON DELETE SET NULL
);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);

-- ---------------------------------------------------------------- curriculum --------
CREATE TABLE courses (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug                 VARCHAR(80)  NOT NULL UNIQUE,
    title                VARCHAR(160) NOT NULL,
    description          TEXT,
    target_language      VARCHAR(8)   NOT NULL DEFAULT 'de',
    instruction_language VARCHAR(8)   NOT NULL DEFAULT 'fr',
    status               VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    is_sample            BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT courses_status_ck CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT courses_slug_ck CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

-- One row per CEFR level inside a course. New levels (A2, B1, B2…) are just new rows.
CREATE TABLE course_levels (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    course_id   UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    cefr_code   VARCHAR(4)   NOT NULL,
    title       VARCHAR(160) NOT NULL,
    description TEXT,
    position    SMALLINT     NOT NULL,
    status      VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT course_levels_cefr_ck CHECK (cefr_code IN ('A0', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    CONSTRAINT course_levels_status_ck CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT course_levels_cefr_uq UNIQUE (course_id, cefr_code),
    CONSTRAINT course_levels_position_uq UNIQUE (course_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE modules (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    level_id    UUID         NOT NULL REFERENCES course_levels (id) ON DELETE CASCADE,
    slug        VARCHAR(80)  NOT NULL,
    title       VARCHAR(160) NOT NULL,
    description TEXT,
    position    SMALLINT     NOT NULL,
    status      VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT modules_status_ck CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT modules_slug_uq UNIQUE (level_id, slug),
    CONSTRAINT modules_position_uq UNIQUE (level_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE lessons (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    module_id         UUID         NOT NULL REFERENCES modules (id) ON DELETE CASCADE,
    slug              VARCHAR(80)  NOT NULL,
    title             VARCHAR(160) NOT NULL,
    summary           VARCHAR(500),
    explanation       TEXT,                                  -- Markdown, written by a teacher
    estimated_minutes SMALLINT     NOT NULL,
    position          SMALLINT     NOT NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    completion_rule   VARCHAR(24)  NOT NULL DEFAULT 'ASSESSMENT_PASSED',
    is_sample         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT lessons_status_ck CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT lessons_minutes_ck CHECK (estimated_minutes BETWEEN 1 AND 240),
    CONSTRAINT lessons_completion_ck
        CHECK (completion_rule IN ('ASSESSMENT_PASSED', 'EXERCISES_ATTEMPTED', 'MANUAL')),
    CONSTRAINT lessons_slug_uq UNIQUE (module_id, slug),
    CONSTRAINT lessons_position_uq UNIQUE (module_id, position) DEFERRABLE INITIALLY DEFERRED
);
CREATE INDEX lessons_module_idx ON lessons (module_id);

-- A lesson unlocks only when all of its prerequisites are completed.
CREATE TABLE lesson_prerequisites (
    lesson_id       UUID NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    prerequisite_id UUID NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    PRIMARY KEY (lesson_id, prerequisite_id),
    CONSTRAINT lesson_prerequisites_self_ck CHECK (lesson_id <> prerequisite_id)
);
CREATE INDEX lesson_prerequisites_prereq_idx ON lesson_prerequisites (prerequisite_id);

CREATE TABLE lesson_objectives (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id   UUID         NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    code        VARCHAR(40)  NOT NULL UNIQUE,                -- e.g. A1.M1.L2.O1
    description VARCHAR(500) NOT NULL,
    skill       VARCHAR(16)  NOT NULL,
    position    SMALLINT     NOT NULL,
    CONSTRAINT lesson_objectives_skill_ck
        CHECK (skill IN ('GRAMMAR', 'VOCABULARY', 'LISTENING', 'READING', 'WRITING', 'SPEAKING')),
    CONSTRAINT lesson_objectives_position_uq UNIQUE (lesson_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE lesson_resources (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id        UUID         NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    type             VARCHAR(16)  NOT NULL,
    title            VARCHAR(160) NOT NULL,
    url              VARCHAR(1000) NOT NULL,
    provider         VARCHAR(40),
    duration_seconds INTEGER,
    transcript       TEXT,
    position         SMALLINT     NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT lesson_resources_type_ck CHECK (type IN ('VIDEO', 'AUDIO', 'IMAGE', 'DOCUMENT', 'LINK')),
    CONSTRAINT lesson_resources_url_ck CHECK (url ~ '^https://'),
    CONSTRAINT lesson_resources_duration_ck CHECK (duration_seconds IS NULL OR duration_seconds > 0)
);
CREATE INDEX lesson_resources_lesson_idx ON lesson_resources (lesson_id);

CREATE TABLE lesson_examples (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id         UUID         NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    german            VARCHAR(500) NOT NULL,
    translation_fr    VARCHAR(500),
    translation_ar    VARCHAR(500),
    note              VARCHAR(500),
    position          SMALLINT     NOT NULL
);
CREATE INDEX lesson_examples_lesson_idx ON lesson_examples (lesson_id);

-- ---------------------------------------------------------------- exercises ---------
-- Mastery check of a lesson (or later: a module checkpoint / exam).
CREATE TABLE assessments (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id     UUID         NOT NULL UNIQUE REFERENCES lessons (id) ON DELETE CASCADE,
    title         VARCHAR(160) NOT NULL,
    passing_score SMALLINT     NOT NULL DEFAULT 80,
    max_attempts  SMALLINT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT assessments_passing_ck CHECK (passing_score BETWEEN 1 AND 100),
    CONSTRAINT assessments_attempts_ck CHECK (max_attempts IS NULL OR max_attempts > 0)
);

-- An exercise belongs EITHER to a lesson's practice set OR to an assessment.
CREATE TABLE exercises (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id      UUID REFERENCES lessons (id) ON DELETE CASCADE,
    assessment_id  UUID REFERENCES assessments (id) ON DELETE CASCADE,
    type           VARCHAR(24)  NOT NULL,
    prompt         TEXT         NOT NULL,
    instructions   VARCHAR(500),
    config         JSONB        NOT NULL DEFAULT '{}'::jsonb, -- answer key for non-option types (never sent to students)
    explanation    TEXT,
    objective_id   UUID REFERENCES lesson_objectives (id) ON DELETE SET NULL,
    skill          VARCHAR(16)  NOT NULL,
    error_tag      VARCHAR(60),                             -- e.g. verb_position_v2
    points         SMALLINT     NOT NULL DEFAULT 1,
    position       SMALLINT     NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT exercises_owner_ck CHECK ((lesson_id IS NULL) <> (assessment_id IS NULL)),
    CONSTRAINT exercises_type_ck CHECK (type IN ('MULTIPLE_CHOICE', 'TRUE_FALSE', 'FILL_BLANK',
        'SENTENCE_ORDER', 'MATCHING', 'TRANSLATION', 'SHORT_ANSWER')),
    CONSTRAINT exercises_skill_ck
        CHECK (skill IN ('GRAMMAR', 'VOCABULARY', 'LISTENING', 'READING', 'WRITING', 'SPEAKING')),
    CONSTRAINT exercises_points_ck CHECK (points BETWEEN 1 AND 100)
);
CREATE INDEX exercises_lesson_idx ON exercises (lesson_id);
CREATE INDEX exercises_assessment_idx ON exercises (assessment_id);

CREATE TABLE exercise_options (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exercise_id UUID         NOT NULL REFERENCES exercises (id) ON DELETE CASCADE,
    label       VARCHAR(500) NOT NULL,
    is_correct  BOOLEAN      NOT NULL DEFAULT FALSE,
    position    SMALLINT     NOT NULL,                 -- for SENTENCE_ORDER: the correct order
    side        VARCHAR(8),                            -- MATCHING: LEFT / RIGHT
    match_key   VARCHAR(40),                           -- MATCHING: LEFT and RIGHT with the same key are a pair
    CONSTRAINT exercise_options_side_ck CHECK (side IS NULL OR side IN ('LEFT', 'RIGHT'))
);
CREATE INDEX exercise_options_exercise_idx ON exercise_options (exercise_id);

CREATE TABLE assessment_attempts (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    assessment_id UUID         NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
    user_id       UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    submitted_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    earned_points NUMERIC(7, 2) NOT NULL,
    max_points    NUMERIC(7, 2) NOT NULL,
    score_percent SMALLINT     NOT NULL,
    passed        BOOLEAN      NOT NULL,
    pending_review BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT assessment_attempts_score_ck CHECK (score_percent BETWEEN 0 AND 100)
);
CREATE INDEX assessment_attempts_user_idx ON assessment_attempts (user_id, assessment_id, submitted_at DESC);

CREATE TABLE student_answers (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exercise_id UUID         NOT NULL REFERENCES exercises (id) ON DELETE CASCADE,
    attempt_id  UUID REFERENCES assessment_attempts (id) ON DELETE CASCADE,
    answer      JSONB        NOT NULL,
    result      VARCHAR(16)  NOT NULL,
    score       NUMERIC(4, 3) NOT NULL,                -- 0.000 … 1.000 of the exercise points
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT student_answers_result_ck
        CHECK (result IN ('CORRECT', 'INCORRECT', 'PARTIAL', 'PENDING_REVIEW')),
    CONSTRAINT student_answers_score_ck CHECK (score BETWEEN 0 AND 1)
);
CREATE INDEX student_answers_user_exercise_idx ON student_answers (user_id, exercise_id, created_at DESC);
CREATE INDEX student_answers_user_created_idx ON student_answers (user_id, created_at DESC);

-- ---------------------------------------------------------------- students ----------
CREATE TABLE student_profiles (
    user_id                 UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    display_name            VARCHAR(80)  NOT NULL,
    ui_locale               VARCHAR(8)   NOT NULL DEFAULT 'fr',
    derja_script            VARCHAR(8)   NOT NULL DEFAULT 'ARABIC',
    learning_goal           VARCHAR(24),
    daily_minutes           SMALLINT,
    target_level            VARCHAR(4),
    target_date             DATE,
    current_course_id       UUID REFERENCES courses (id) ON DELETE SET NULL,
    current_level_id        UUID REFERENCES course_levels (id) ON DELETE SET NULL,
    onboarding_completed_at TIMESTAMPTZ,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT student_profiles_locale_ck CHECK (ui_locale IN ('fr', 'ar', 'en')),
    CONSTRAINT student_profiles_script_ck CHECK (derja_script IN ('ARABIC', 'LATIN')),
    CONSTRAINT student_profiles_goal_ck CHECK (learning_goal IS NULL OR learning_goal IN
        ('AUSBILDUNG', 'STUDIUM', 'PFLEGE', 'FAMILY', 'EXAM', 'WORK', 'PERSONAL')),
    CONSTRAINT student_profiles_minutes_ck CHECK (daily_minutes IS NULL OR daily_minutes BETWEEN 5 AND 240),
    CONSTRAINT student_profiles_target_ck
        CHECK (target_level IS NULL OR target_level IN ('A1', 'A2', 'B1', 'B2', 'C1'))
);

CREATE TABLE lesson_progress (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    lesson_id        UUID        NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    status           VARCHAR(16) NOT NULL,
    best_score       SMALLINT,
    started_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at     TIMESTAMPTZ,
    last_activity_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT lesson_progress_status_ck CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT lesson_progress_completed_ck CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL)),
    CONSTRAINT lesson_progress_score_ck CHECK (best_score IS NULL OR best_score BETWEEN 0 AND 100),
    CONSTRAINT lesson_progress_uq UNIQUE (user_id, lesson_id)
);
CREATE INDEX lesson_progress_user_activity_idx ON lesson_progress (user_id, last_activity_at DESC);

CREATE TABLE student_skills (
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    skill      VARCHAR(16)  NOT NULL,
    score      NUMERIC(5, 2) NOT NULL DEFAULT 0,       -- 0–100, exponentially weighted
    attempts   INTEGER      NOT NULL DEFAULT 0,
    correct    INTEGER      NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, skill),
    CONSTRAINT student_skills_skill_ck
        CHECK (skill IN ('GRAMMAR', 'VOCABULARY', 'LISTENING', 'READING', 'WRITING', 'SPEAKING')),
    CONSTRAINT student_skills_score_ck CHECK (score BETWEEN 0 AND 100)
);

CREATE TABLE student_errors (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    error_tag        VARCHAR(60) NOT NULL,
    objective_id     UUID REFERENCES lesson_objectives (id) ON DELETE SET NULL,
    last_exercise_id UUID REFERENCES exercises (id) ON DELETE SET NULL,
    occurrences      INTEGER     NOT NULL DEFAULT 1,
    first_seen_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at      TIMESTAMPTZ,
    CONSTRAINT student_errors_uq UNIQUE (user_id, error_tag)
);

CREATE TABLE student_achievements (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code        VARCHAR(40) NOT NULL,
    unlocked_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT student_achievements_uq UNIQUE (user_id, code)
);

-- ---------------------------------------------------------------- vocabulary --------
CREATE TABLE vocabulary_items (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id           UUID REFERENCES lessons (id) ON DELETE SET NULL,
    german              VARCHAR(160) NOT NULL,
    article             VARCHAR(3),
    plural              VARCHAR(160),
    part_of_speech      VARCHAR(16)  NOT NULL,
    translation_fr      VARCHAR(255) NOT NULL,
    translation_ar      VARCHAR(255),
    example_de          VARCHAR(500),
    example_translation VARCHAR(500),
    audio_url           VARCHAR(1000),
    cefr_level          VARCHAR(4)   NOT NULL,
    is_sample           BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT vocabulary_items_article_ck CHECK (article IS NULL OR article IN ('der', 'die', 'das')),
    CONSTRAINT vocabulary_items_pos_ck CHECK (part_of_speech IN
        ('NOUN', 'VERB', 'ADJECTIVE', 'ADVERB', 'PHRASE', 'PRONOUN', 'PREPOSITION', 'NUMBER', 'OTHER')),
    CONSTRAINT vocabulary_items_audio_ck CHECK (audio_url IS NULL OR audio_url ~ '^https://')
);
CREATE INDEX vocabulary_items_lesson_idx ON vocabulary_items (lesson_id);

-- Spaced-repetition state of one item for one student (SM-2 scheduling).
CREATE TABLE vocabulary_reviews (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    item_id          UUID         NOT NULL REFERENCES vocabulary_items (id) ON DELETE CASCADE,
    ease_factor      NUMERIC(4, 2) NOT NULL DEFAULT 2.50,
    interval_days    INTEGER      NOT NULL DEFAULT 0,
    repetitions      INTEGER      NOT NULL DEFAULT 0,
    lapses           INTEGER      NOT NULL DEFAULT 0,
    review_count     INTEGER      NOT NULL DEFAULT 0,
    due_at           TIMESTAMPTZ  NOT NULL,
    last_reviewed_at TIMESTAMPTZ,
    last_rating      VARCHAR(8),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT vocabulary_reviews_uq UNIQUE (user_id, item_id),
    CONSTRAINT vocabulary_reviews_ease_ck CHECK (ease_factor BETWEEN 1.30 AND 5.00),
    CONSTRAINT vocabulary_reviews_rating_ck
        CHECK (last_rating IS NULL OR last_rating IN ('AGAIN', 'HARD', 'GOOD', 'EASY'))
);
CREATE INDEX vocabulary_reviews_due_idx ON vocabulary_reviews (user_id, due_at);

CREATE TABLE revision_sessions (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type           VARCHAR(16) NOT NULL,
    started_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at   TIMESTAMPTZ,
    items_reviewed INTEGER     NOT NULL DEFAULT 0,
    items_correct  INTEGER     NOT NULL DEFAULT 0,
    CONSTRAINT revision_sessions_type_ck CHECK (type IN ('VOCABULARY', 'MISTAKES', 'MIXED')),
    CONSTRAINT revision_sessions_counts_ck CHECK (items_correct BETWEEN 0 AND items_reviewed)
);
CREATE INDEX revision_sessions_user_idx ON revision_sessions (user_id, started_at DESC);

-- ---------------------------------------------------------------- AI tutor ----------
CREATE TABLE tutor_conversations (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    lesson_id   UUID REFERENCES lessons (id) ON DELETE SET NULL,
    title       VARCHAR(160) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX tutor_conversations_user_idx ON tutor_conversations (user_id, updated_at DESC);

CREATE TABLE tutor_messages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID        NOT NULL REFERENCES tutor_conversations (id) ON DELETE CASCADE,
    role            VARCHAR(16) NOT NULL,
    content         TEXT        NOT NULL,
    status          VARCHAR(16) NOT NULL DEFAULT 'OK',
    provider        VARCHAR(32),
    model           VARCHAR(64),
    input_tokens    INTEGER,
    output_tokens   INTEGER,
    latency_ms      INTEGER,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT tutor_messages_role_ck CHECK (role IN ('STUDENT', 'TUTOR')),
    CONSTRAINT tutor_messages_status_ck CHECK (status IN ('OK', 'FAILED')),
    CONSTRAINT tutor_messages_length_ck CHECK (char_length(content) <= 20000)
);
CREATE INDEX tutor_messages_conversation_idx ON tutor_messages (conversation_id, created_at);

-- Per-student daily usage, for quotas and cost tracking.
CREATE TABLE tutor_usage_daily (
    user_id       UUID    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    usage_date    DATE    NOT NULL,
    messages      INTEGER NOT NULL DEFAULT 0,
    input_tokens  BIGINT  NOT NULL DEFAULT 0,
    output_tokens BIGINT  NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, usage_date)
);
CREATE INDEX tutor_usage_daily_date_idx ON tutor_usage_daily (usage_date);

-- ---------------------------------------------------------------- notifications -----
CREATE TABLE notifications (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(32)  NOT NULL,
    title      VARCHAR(160) NOT NULL,
    body       VARCHAR(500),
    link       VARCHAR(255),
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user_idx ON notifications (user_id, created_at DESC);
