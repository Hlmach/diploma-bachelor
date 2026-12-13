ALTER TABLE lesson_sessions
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'CONDUCTED';

UPDATE lesson_sessions
SET status = 'CONDUCTED'
WHERE status IS NULL OR TRIM(status) = '';

CREATE INDEX IF NOT EXISTS idx_lesson_sessions_enrollment_status_date
    ON lesson_sessions (enrollment_id, status, lesson_date);