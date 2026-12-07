-- =====================================================================================
-- Server voice (TTS) usage per student and day.
-- The daily character budget used to live in memory (reset at every restart, one counter per
-- instance). Persisting it makes the limit hold across restarts and instances, and lets the admin
-- AI dashboard report voice usage next to the token-based features.
-- =====================================================================================

CREATE TABLE tutor_voice_usage_daily (
    user_id     UUID    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    usage_date  DATE    NOT NULL,
    requests    INTEGER NOT NULL DEFAULT 0,
    characters  INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, usage_date),
    CONSTRAINT tutor_voice_usage_requests_ck CHECK (requests >= 0),
    CONSTRAINT tutor_voice_usage_characters_ck CHECK (characters >= 0)
);
CREATE INDEX tutor_voice_usage_date_idx ON tutor_voice_usage_daily (usage_date);
