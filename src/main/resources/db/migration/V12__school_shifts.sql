CREATE TABLE IF NOT EXISTS school_shifts (
    id SERIAL PRIMARY KEY,
    school_id INTEGER NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    name VARCHAR(80) NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_school_shift_name UNIQUE (school_id, name)
);

CREATE INDEX IF NOT EXISTS idx_school_shifts_school
    ON school_shifts (school_id, sort_order, id);

INSERT INTO school_shifts (school_id, name, is_default, sort_order)
SELECT id, '1-ша зміна (основна)', TRUE, 1
FROM schools
ON CONFLICT (school_id, name) DO NOTHING;

ALTER TABLE school_bells
    ADD COLUMN IF NOT EXISTS shift_id INTEGER NULL REFERENCES school_shifts(id) ON DELETE CASCADE;

UPDATE school_bells sb
SET shift_id = ss.id
FROM school_shifts ss
WHERE ss.school_id = sb.school_id
  AND ss.is_default = TRUE
  AND sb.shift_id IS NULL;

ALTER TABLE school_bells
    ALTER COLUMN shift_id SET NOT NULL;

DROP INDEX IF EXISTS uk_school_bells_school_lesson;
CREATE UNIQUE INDEX IF NOT EXISTS uk_school_bells_shift_lesson
    ON school_bells (shift_id, lesson_number);

CREATE INDEX IF NOT EXISTS idx_school_bells_shift_id
    ON school_bells (shift_id);

ALTER TABLE study_groups
    ADD COLUMN IF NOT EXISTS shift_id INTEGER NULL REFERENCES school_shifts(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_study_groups_shift_id
    ON study_groups (shift_id);