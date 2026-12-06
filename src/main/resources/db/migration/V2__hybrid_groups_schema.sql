CREATE TABLE study_groups (
    id SERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    group_type VARCHAR(20) NOT NULL DEFAULT 'CLASS',
    academic_year VARCHAR(20) NOT NULL,
    curator_id INT REFERENCES users(id) ON DELETE SET NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_study_group_type CHECK (group_type IN ('CLASS', 'SUBGROUP'))
);

CREATE INDEX idx_study_groups_curator ON study_groups(curator_id);
CREATE INDEX idx_study_groups_active ON study_groups(is_active);

CREATE TABLE group_members (
    group_id INT NOT NULL REFERENCES study_groups(id) ON DELETE CASCADE,
    student_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (group_id, student_id)
);

CREATE INDEX idx_group_members_student ON group_members(student_id);

ALTER TABLE subjects
    ADD COLUMN default_format VARCHAR(20) NOT NULL DEFAULT 'HYBRID';

ALTER TABLE subjects
    ADD CONSTRAINT chk_subject_default_format
    CHECK (default_format IN ('INDIVIDUAL', 'GROUP', 'HYBRID'));

ALTER TABLE enrollments
    ALTER COLUMN student_id DROP NOT NULL;

ALTER TABLE enrollments
    ADD COLUMN group_id INT REFERENCES study_groups(id) ON DELETE CASCADE;

ALTER TABLE enrollments
    ADD CONSTRAINT chk_enrollment_target
    CHECK (
        (student_id IS NOT NULL AND group_id IS NULL) OR
        (student_id IS NULL AND group_id IS NOT NULL)
    );

CREATE INDEX idx_enrollments_group ON enrollments(group_id);

WITH duplicates AS (
    SELECT
        id AS duplicate_id,
        MIN(id) OVER (PARTITION BY teacher_id, subject_id, student_id) AS primary_id
    FROM enrollments
    WHERE student_id IS NOT NULL
)
UPDATE lessons l
SET enrollment_id = d.primary_id
FROM duplicates d
WHERE l.enrollment_id = d.duplicate_id
  AND d.duplicate_id <> d.primary_id;

WITH duplicates AS (
    SELECT
        id AS duplicate_id,
        MIN(id) OVER (PARTITION BY teacher_id, subject_id, student_id) AS primary_id
    FROM enrollments
    WHERE student_id IS NOT NULL
)
DELETE FROM enrollments e
USING duplicates d
WHERE e.id = d.duplicate_id
  AND d.duplicate_id <> d.primary_id;

CREATE UNIQUE INDEX uq_enrollment_individual
    ON enrollments(teacher_id, subject_id, student_id)
    WHERE student_id IS NOT NULL;

CREATE UNIQUE INDEX uq_enrollment_group
    ON enrollments(teacher_id, subject_id, group_id)
    WHERE group_id IS NOT NULL;

CREATE TABLE lesson_sessions (
    id SERIAL PRIMARY KEY,
    enrollment_id INT NOT NULL REFERENCES enrollments(id) ON DELETE CASCADE,
    lesson_date TIMESTAMP NOT NULL,
    lesson_type VARCHAR(255) NOT NULL DEFAULT 'PRACTICAL',
    topic VARCHAR(255),
    homework TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_lesson_sessions_enrollment_date ON lesson_sessions(enrollment_id, lesson_date);

CREATE TABLE lesson_records (
    id SERIAL PRIMARY KEY,
    session_id INT NOT NULL REFERENCES lesson_sessions(id) ON DELETE CASCADE,
    student_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    grade INT,
    is_present BOOLEAN NOT NULL DEFAULT TRUE,
    teacher_comment VARCHAR(255),
    CONSTRAINT chk_lesson_record_grade CHECK (grade IS NULL OR (grade BETWEEN 1 AND 12)),
    CONSTRAINT uq_session_student UNIQUE (session_id, student_id)
);

CREATE INDEX idx_lesson_records_student ON lesson_records(student_id);
CREATE INDEX idx_lesson_records_session ON lesson_records(session_id);

INSERT INTO lesson_sessions (id, enrollment_id, lesson_date, lesson_type, topic, homework)
SELECT id, enrollment_id, lesson_date, COALESCE(lesson_type, 'PRACTICAL'), topic, homework
FROM lessons;

SELECT setval(
    pg_get_serial_sequence('lesson_sessions', 'id'),
    COALESCE((SELECT MAX(id) FROM lesson_sessions), 1),
    true
);

INSERT INTO lesson_records (session_id, student_id, grade, is_present)
SELECT l.id, e.student_id, l.grade, COALESCE(l.is_present, TRUE)
FROM lessons l
JOIN enrollments e ON l.enrollment_id = e.id
WHERE e.student_id IS NOT NULL;

DROP TABLE lessons;