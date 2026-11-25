-- Course title/description translations (same format as the other content tables).
ALTER TABLE courses ADD COLUMN translations JSONB NOT NULL DEFAULT '{}'::jsonb;
