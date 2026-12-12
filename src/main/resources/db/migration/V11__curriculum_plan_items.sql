CREATE TABLE IF NOT EXISTS curriculum_plan_items (
    id SERIAL PRIMARY KEY,
    enrollment_id INTEGER NOT NULL REFERENCES enrollments(id) ON DELETE CASCADE,
    academic_term_id INTEGER REFERENCES academic_terms(id) ON DELETE SET NULL,
    lesson_order INTEGER NOT NULL DEFAULT 1,
    hours INTEGER NOT NULL DEFAULT 1,
    lesson_type VARCHAR(40) DEFAULT 'LESSON',
    topic VARCHAR(500) NOT NULL,
    homework VARCHAR(500),
    planned_date DATE,
    notes VARCHAR(300)
);

CREATE INDEX IF NOT EXISTS idx_curriculum_plan_enrollment_term
    ON curriculum_plan_items (enrollment_id, academic_term_id, lesson_order);