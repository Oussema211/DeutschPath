-- =====================================================================================
-- Active study time per student and day (Africa/Tunis days, like streaks).
-- The browser reports short slices while the student is active; the server never credits more than
-- the real time elapsed since the previous report, so several open tabs count once.
-- =====================================================================================

CREATE TABLE study_time_daily (
    user_id       UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    study_date    DATE        NOT NULL,
    seconds       INTEGER     NOT NULL DEFAULT 0,
    last_ping_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, study_date),
    CONSTRAINT study_time_daily_seconds_ck CHECK (seconds BETWEEN 0 AND 86400)
);
