CREATE TABLE IF NOT EXISTS teacher_substitutions (
    id SERIAL PRIMARY KEY,
    school_id INTEGER NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    enrollment_id INTEGER NOT NULL REFERENCES enrollments(id) ON DELETE CASCADE,
    original_teacher_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    substitute_teacher_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    reason VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_teacher_sub_school ON teacher_substitutions(school_id);
CREATE INDEX IF NOT EXISTS idx_teacher_sub_substitute ON teacher_substitutions(substitute_teacher_id, is_active, start_date, end_date);
CREATE INDEX IF NOT EXISTS idx_teacher_sub_enrollment ON teacher_substitutions(enrollment_id, is_active, start_date, end_date);

ALTER TABLE lesson_sessions
    ADD COLUMN IF NOT EXISTS conducted_by_teacher_id INTEGER REFERENCES users(id) ON DELETE SET NULL;