-- Listening clips and reading texts of a lesson or level exam; several questions share one passage.
CREATE TABLE lesson_passages (
    id           UUID PRIMARY KEY,
    lesson_id    UUID         NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    kind         VARCHAR(16)  NOT NULL,
    title        VARCHAR(160) NOT NULL,
    german       TEXT         NOT NULL,                 -- the text, or the transcript of the audio
    audio_url    VARCHAR(300),
    position     SMALLINT     NOT NULL,
    translations JSONB        NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT lesson_passages_kind_ck CHECK (kind IN ('LISTENING', 'READING')),
    -- Files served with the web app (/audio/…) or an https address.
    CONSTRAINT lesson_passages_audio_ck CHECK (audio_url IS NULL OR audio_url ~ '^(https://|/audio/)'),
    CONSTRAINT lesson_passages_listening_ck CHECK (kind <> 'LISTENING' OR audio_url IS NOT NULL)
);
CREATE INDEX lesson_passages_lesson_idx ON lesson_passages (lesson_id);

ALTER TABLE exercises ADD COLUMN passage_id UUID REFERENCES lesson_passages (id) ON DELETE SET NULL;
CREATE INDEX exercises_passage_idx ON exercises (passage_id);

-- Order of the words inside their lesson (the lesson page lists them).
ALTER TABLE vocabulary_items ADD COLUMN position SMALLINT NOT NULL DEFAULT 0;
