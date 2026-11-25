-- =====================================================================================
-- Level exams and DeutschPath certificates.
-- A level exam is a lesson of kind EXAM (last module of a level); passing its assessment issues a
-- certificate for that level. Certificates are school completion certificates, NOT official
-- Goethe / telc / ÖSD certificates; the certificate page says so.
-- =====================================================================================

ALTER TABLE lessons ADD COLUMN kind VARCHAR(16) NOT NULL DEFAULT 'LESSON';
ALTER TABLE lessons ADD CONSTRAINT lessons_kind_ck CHECK (kind IN ('LESSON', 'EXAM'));

CREATE TABLE certificates (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    course_id     UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    cefr_code     VARCHAR(4)   NOT NULL,
    exam_lesson_id UUID        REFERENCES lessons (id) ON DELETE SET NULL,
    holder_name   VARCHAR(80)  NOT NULL,                -- name at issue time
    score_percent SMALLINT     NOT NULL,
    code          VARCHAR(16)  NOT NULL UNIQUE,         -- public verification code
    issued_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT certificates_score_ck CHECK (score_percent BETWEEN 0 AND 100),
    CONSTRAINT certificates_level_uq UNIQUE (user_id, course_id, cefr_code)
);
CREATE INDEX certificates_user_idx ON certificates (user_id, issued_at DESC);
