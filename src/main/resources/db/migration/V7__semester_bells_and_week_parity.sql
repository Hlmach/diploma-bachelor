ALTER TABLE schools
    ADD COLUMN IF NOT EXISTS semester_start_date DATE,
    ADD COLUMN IF NOT EXISTS semester_end_date DATE,
    ADD COLUMN IF NOT EXISTS invert_week_parity BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE schedule_slots
    ADD COLUMN IF NOT EXISTS week_parity VARCHAR(16) NOT NULL DEFAULT 'EVERY';

CREATE TABLE IF NOT EXISTS school_bells (
    id SERIAL PRIMARY KEY,
    lesson_number INTEGER NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    shift_name VARCHAR(60)
);

DO $$
DECLARE
    school_id_type TEXT;
BEGIN
    SELECT format_type(a.atttypid, a.atttypmod)
    INTO school_id_type
    FROM pg_attribute a
    JOIN pg_class c ON a.attrelid = c.oid
    WHERE c.relname = 'schools' AND a.attname = 'id' AND a.attnum > 0;

    IF school_id_type IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'school_bells' AND column_name = 'school_id'
    ) THEN
        EXECUTE format('ALTER TABLE school_bells ADD COLUMN school_id %s NOT NULL', school_id_type);
        EXECUTE 'ALTER TABLE school_bells ADD CONSTRAINT fk_school_bells_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE';
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_school_bells_school_lesson
    ON school_bells (school_id, lesson_number);

CREATE INDEX IF NOT EXISTS idx_school_bells_school_id
    ON school_bells (school_id);