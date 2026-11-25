-- =====================================================================================
-- AI teacher memory and live voice.
-- tutor_memory: short notes the teacher keeps about each student across conversations
--   (what they struggle with, what was practised, interests), refreshed from recent turns.
-- tutor_live_sessions: one row per real-time voice session (Gemini Live). Seconds are reserved
--   when the session token is issued and settled when the session ends, so the daily limit holds
--   even if the browser never reports back.
-- =====================================================================================

CREATE TABLE tutor_memory (
    user_id           UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    notes             TEXT        NOT NULL,
    summarized_until  TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE tutor_live_sessions (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    conversation_id  UUID        NOT NULL REFERENCES tutor_conversations (id) ON DELETE CASCADE,
    usage_date       DATE        NOT NULL,
    reserved_seconds INTEGER     NOT NULL,
    used_seconds     INTEGER,
    model            VARCHAR(64) NOT NULL,
    started_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at         TIMESTAMPTZ,
    CONSTRAINT tutor_live_reserved_ck CHECK (reserved_seconds > 0),
    CONSTRAINT tutor_live_used_ck CHECK (used_seconds IS NULL OR used_seconds BETWEEN 0 AND reserved_seconds)
);
CREATE INDEX tutor_live_sessions_user_day_idx ON tutor_live_sessions (user_id, usage_date);
