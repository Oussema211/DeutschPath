-- One sitting of one module (reading, listening, writing, speaking) of a mock exam. The exams
-- themselves are files (content/mock-*.json); modules can be taken and repeated separately.
CREATE TABLE mock_exam_sittings (
    id            UUID PRIMARY KEY,
    user_id       UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exam          VARCHAR(40)  NOT NULL,
    skill         VARCHAR(16)  NOT NULL,
    started_at    TIMESTAMPTZ  NOT NULL,
    deadline      TIMESTAMPTZ,                          -- null: speaking, graded part by part
    submitted_at  TIMESTAMPTZ,
    answers       JSONB        NOT NULL DEFAULT '{}'::jsonb,
    evaluations   JSONB        NOT NULL DEFAULT '{}'::jsonb, -- writing and speaking, one per part
    score         SMALLINT,                             -- null until every part is graded
    self_assessed BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT mock_exam_sittings_skill_ck CHECK (skill IN ('LESEN', 'HOEREN', 'SCHREIBEN', 'SPRECHEN')),
    CONSTRAINT mock_exam_sittings_score_ck CHECK (score IS NULL OR score BETWEEN 0 AND 100)
);
CREATE INDEX mock_exam_sittings_user_idx ON mock_exam_sittings (user_id, exam, skill, started_at DESC);
CREATE UNIQUE INDEX mock_exam_sittings_open_uq ON mock_exam_sittings (user_id, exam, skill) WHERE submitted_at IS NULL;
