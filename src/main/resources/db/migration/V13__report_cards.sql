CREATE TABLE IF NOT EXISTS student_report_cards (
    id SERIAL PRIMARY KEY,
    school_id INTEGER NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    study_group_id INTEGER NOT NULL REFERENCES study_groups(id) ON DELETE CASCADE,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    academic_year_id INTEGER NOT NULL REFERENCES academic_years(id) ON DELETE CASCADE,
    period_type VARCHAR(20) NOT NULL,
    missed_total INTEGER NOT NULL DEFAULT 0,
    missed_illness INTEGER NOT NULL DEFAULT 0,
    council_decision VARCHAR(255),
    protocol_number VARCHAR(50),
    protocol_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    published_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_report_card_student_year_period UNIQUE (study_group_id, student_id, academic_year_id, period_type)
);

CREATE INDEX IF NOT EXISTS idx_report_cards_group_year_period
    ON student_report_cards (study_group_id, academic_year_id, period_type);

CREATE INDEX IF NOT EXISTS idx_report_cards_student
    ON student_report_cards (student_id, academic_year_id);

CREATE TABLE IF NOT EXISTS student_report_card_items (
    id SERIAL PRIMARY KEY,
    report_card_id INTEGER NOT NULL REFERENCES student_report_cards(id) ON DELETE CASCADE,
    subject_id INTEGER NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    subject_name VARCHAR(150) NOT NULL,
    teacher_name VARCHAR(150),
    journal_order INTEGER NOT NULL DEFAULT 100,
    term1_grade VARCHAR(20),
    term2_grade VARCHAR(20),
    annual_grade VARCHAR(20),
    adjusted_grade VARCHAR(20),
    final_grade VARCHAR(20),
    CONSTRAINT uq_report_card_item_subject UNIQUE (report_card_id, subject_id)
);

CREATE INDEX IF NOT EXISTS idx_report_card_items_card
    ON student_report_card_items (report_card_id, journal_order, id);

INSERT INTO school_lesson_types (school_id, code, name, short_name, badge_color, icon_class, weight, is_summary, sort_order, is_active)
SELECT id, 'ANNUAL', 'Річна оцінка', 'Річна', 'primary', 'fa-medal', 2.0, TRUE, 6, TRUE
FROM schools
ON CONFLICT (school_id, code) DO NOTHING;

INSERT INTO school_lesson_types (school_id, code, name, short_name, badge_color, icon_class, weight, is_summary, sort_order, is_active)
SELECT id, 'ADJUSTED', 'Скоригована оцінка', 'Скориг.', 'info', 'fa-pen-to-square', 2.0, TRUE, 7, TRUE
FROM schools
ON CONFLICT (school_id, code) DO NOTHING;