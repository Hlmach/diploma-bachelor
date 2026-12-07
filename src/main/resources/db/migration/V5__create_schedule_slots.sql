CREATE TABLE IF NOT EXISTS schedule_slots (
    id BIGSERIAL PRIMARY KEY,
    enrollment_id BIGINT NOT NULL,
    day_of_week VARCHAR(20) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    lesson_number INTEGER,
    room VARCHAR(100),
    lesson_type VARCHAR(50) NOT NULL DEFAULT 'PRACTICAL',
    valid_from DATE,
    valid_to DATE,
    CONSTRAINT fk_schedule_slots_enrollment
        FOREIGN KEY (enrollment_id)
        REFERENCES enrollments (id)
        ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_schedule_slots_day_of_week
    ON schedule_slots (day_of_week);

CREATE INDEX IF NOT EXISTS idx_schedule_slots_enrollment_id
    ON schedule_slots (enrollment_id);