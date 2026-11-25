-- The development sample course is replaced by the official content pack (classpath:content).
-- No-op in production (sample rows never existed there). Tests re-insert the sample course
-- afterwards through the repeatable db/seed-dev migration.
UPDATE student_profiles SET current_course_id = NULL, current_level_id = NULL
WHERE current_course_id IN (SELECT id FROM courses WHERE is_sample);
DELETE FROM vocabulary_items WHERE is_sample;
DELETE FROM courses WHERE is_sample;
