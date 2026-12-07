ALTER TABLE schedule_slots
    ALTER COLUMN id TYPE INTEGER,
    ALTER COLUMN day_of_week TYPE VARCHAR(16),
    ALTER COLUMN lesson_type TYPE VARCHAR(32),
    ALTER COLUMN lesson_type DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

DO $$
DECLARE
    school_id_type TEXT;
    enrollment_id_type TEXT;
BEGIN
    SELECT format_type(a.atttypid, a.atttypmod)
    INTO school_id_type
    FROM pg_attribute a
    JOIN pg_class c ON a.attrelid = c.oid
    WHERE c.relname = 'schools' AND a.attname = 'id' AND a.attnum > 0;

    SELECT format_type(a.atttypid, a.atttypmod)
    INTO enrollment_id_type
    FROM pg_attribute a
    JOIN pg_class c ON a.attrelid = c.oid
    WHERE c.relname = 'enrollments' AND a.attname = 'id' AND a.attnum > 0;

    IF enrollment_id_type IS NOT NULL THEN
        EXECUTE format('ALTER TABLE schedule_slots ALTER COLUMN enrollment_id TYPE %s', enrollment_id_type);
    END IF;

    IF school_id_type IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'schedule_slots' AND column_name = 'school_id'
    ) THEN
        EXECUTE format('ALTER TABLE schedule_slots ADD COLUMN school_id %s NOT NULL', school_id_type);
        EXECUTE 'ALTER TABLE schedule_slots ADD CONSTRAINT fk_schedule_slots_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE';
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_schedule_slots_school_id
    ON schedule_slots (school_id);