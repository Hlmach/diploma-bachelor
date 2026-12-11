CREATE TABLE IF NOT EXISTS academic_years (
    id SERIAL PRIMARY KEY,
    school_id INTEGER NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    name VARCHAR(20) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_academic_year_dates CHECK (start_date <= end_date)
);

CREATE INDEX IF NOT EXISTS idx_academic_years_school_active
    ON academic_years(school_id, is_active);

CREATE TABLE IF NOT EXISTS academic_terms (
    id SERIAL PRIMARY KEY,
    academic_year_id INTEGER NOT NULL REFERENCES academic_years(id) ON DELETE CASCADE,
    term_number INTEGER NOT NULL,
    name VARCHAR(50) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_academic_term_dates CHECK (start_date <= end_date),
    CONSTRAINT uq_academic_year_term_number UNIQUE (academic_year_id, term_number)
);

CREATE TABLE IF NOT EXISTS academic_breaks (
    id SERIAL PRIMARY KEY,
    academic_year_id INTEGER NOT NULL REFERENCES academic_years(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    break_type VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    target_grade INTEGER NULL,
    is_auto_generated BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_academic_break_dates CHECK (start_date <= end_date)
);

CREATE INDEX IF NOT EXISTS idx_academic_breaks_year_dates
    ON academic_breaks(academic_year_id, start_date, end_date);

ALTER TABLE study_groups
    ADD COLUMN IF NOT EXISTS grade_level INTEGER NULL;