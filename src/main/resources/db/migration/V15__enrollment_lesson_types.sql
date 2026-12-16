ALTER TABLE school_lesson_types
    ADD COLUMN IF NOT EXISTS is_default BOOLEAN NOT NULL DEFAULT TRUE;

UPDATE school_lesson_types
SET is_default = TRUE
WHERE is_default IS NULL;

CREATE TABLE IF NOT EXISTS enrollment_lesson_types (
    id SERIAL PRIMARY KEY,
    enrollment_id INTEGER NOT NULL REFERENCES enrollments(id) ON DELETE CASCADE,
    school_lesson_type_id INTEGER NOT NULL REFERENCES school_lesson_types(id) ON DELETE CASCADE,
    custom_weight DOUBLE PRECISION NULL,
    counts_toward_thematic BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_enrollment_school_lesson_type UNIQUE (enrollment_id, school_lesson_type_id)
);

CREATE INDEX IF NOT EXISTS idx_enrollment_lesson_types_enrollment
    ON enrollment_lesson_types (enrollment_id, sort_order, id);

CREATE INDEX IF NOT EXISTS idx_enrollment_lesson_types_school_type
    ON enrollment_lesson_types (school_lesson_type_id);