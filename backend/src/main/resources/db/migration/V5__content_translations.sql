-- =====================================================================================
-- Multilingual content. The existing text columns stay the French source; translations live in
-- a JSONB map per row: {"en": {"title": "…", "explanation": "…"}, "ar": {…}}.
-- Missing languages/fields fall back to the French column, so partial translations are safe.
-- =====================================================================================

ALTER TABLE course_levels     ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE modules           ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE lessons           ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE lesson_objectives ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE lesson_resources  ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE lesson_examples   ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE lesson_examples   ADD COLUMN translation_en VARCHAR(500);
ALTER TABLE assessments       ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE exercises         ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE exercise_options  ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE vocabulary_items  ADD COLUMN translation_en VARCHAR(255);
ALTER TABLE vocabulary_items  ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;

-- Content imported from versioned content packs (src/main/resources/content). The importer
-- only rewrites a lesson when its pack checksum changed, and never deletes student progress.
ALTER TABLE lessons ADD COLUMN content_source   VARCHAR(40);
ALTER TABLE lessons ADD COLUMN content_checksum VARCHAR(64);
