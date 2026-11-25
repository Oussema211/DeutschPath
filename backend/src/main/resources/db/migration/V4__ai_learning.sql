-- AI learning features: usage accounting, response cache, writing feedback history,
-- generated practice sets (shared between students to avoid repeated generation) and placement.

CREATE TABLE ai_usage_daily (
    user_id       UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    usage_date    DATE        NOT NULL,
    feature       VARCHAR(24) NOT NULL,
    requests      INTEGER     NOT NULL DEFAULT 0,
    input_tokens  BIGINT      NOT NULL DEFAULT 0,
    output_tokens BIGINT      NOT NULL DEFAULT 0,
    audio_seconds INTEGER     NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, usage_date, feature)
);
CREATE INDEX ai_usage_daily_date_idx ON ai_usage_daily (usage_date);

-- Identical requests (same exercise + same answer, same text) are answered from here.
CREATE TABLE ai_response_cache (
    cache_key  CHAR(64)    PRIMARY KEY,
    feature    VARCHAR(24) NOT NULL,
    response   JSONB       NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ai_response_cache_created_idx ON ai_response_cache (created_at);

CREATE TABLE ai_writing_submissions (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    task       VARCHAR(600),
    text       TEXT        NOT NULL,
    cefr       VARCHAR(4)  NOT NULL,
    score      SMALLINT    NOT NULL,
    feedback   JSONB       NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ai_writing_submissions_user_idx ON ai_writing_submissions (user_id, created_at DESC);

CREATE TABLE ai_practice_sets (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    skill        VARCHAR(16) NOT NULL,
    cefr         VARCHAR(4)  NOT NULL,
    difficulty   SMALLINT    NOT NULL,
    topic        VARCHAR(60) NOT NULL,
    content      JSONB       NOT NULL,
    provider     VARCHAR(32),
    model        VARCHAR(64),
    reports      INTEGER     NOT NULL DEFAULT 0,
    times_served INTEGER     NOT NULL DEFAULT 0,
    created_by   UUID REFERENCES users (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ai_practice_sets_lookup_idx ON ai_practice_sets (skill, cefr, difficulty, topic);

CREATE TABLE ai_practice_attempts (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    set_id        UUID        NOT NULL REFERENCES ai_practice_sets (id) ON DELETE CASCADE,
    score_percent SMALLINT,
    reported      BOOLEAN     NOT NULL DEFAULT false,
    served_at     TIMESTAMPTZ NOT NULL,
    submitted_at  TIMESTAMPTZ,
    CONSTRAINT ai_practice_attempts_uq UNIQUE (user_id, set_id)
);

CREATE TABLE placement_attempts (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    status       VARCHAR(16) NOT NULL,
    state        JSONB       NOT NULL,
    result       JSONB,
    started_at   TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ
);
CREATE INDEX placement_attempts_user_idx ON placement_attempts (user_id, started_at DESC);
CREATE UNIQUE INDEX placement_attempts_one_open ON placement_attempts (user_id) WHERE status = 'IN_PROGRESS';
