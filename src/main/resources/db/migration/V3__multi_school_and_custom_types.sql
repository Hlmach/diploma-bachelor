CREATE TABLE schools (
    id SERIAL PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    short_name VARCHAR(80),
    city VARCHAR(100),
    school_type VARCHAR(30) NOT NULL DEFAULT 'GENERAL',
    curator_label VARCHAR(60) NOT NULL DEFAULT 'Класний керівник',
    group_label VARCHAR(60) NOT NULL DEFAULT 'Клас / Група',
    lesson_label VARCHAR(60) NOT NULL DEFAULT 'Урок',
    default_teaching_format VARCHAR(20) NOT NULL DEFAULT 'GROUP',
    max_grade INT NOT NULL DEFAULT 12,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE school_lesson_types (
    id SERIAL PRIMARY KEY,
    school_id INT NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(100) NOT NULL,
    short_name VARCHAR(25) NOT NULL,
    badge_color VARCHAR(20) NOT NULL DEFAULT 'primary',
    icon_class VARCHAR(50) NOT NULL DEFAULT 'fa-book-open',
    weight DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    is_summary BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_school_lesson_type_code UNIQUE (school_id, code)
);

CREATE INDEX idx_school_lesson_types_school ON school_lesson_types(school_id);

CREATE TABLE school_group_types (
    id SERIAL PRIMARY KEY,
    school_id INT NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(100) NOT NULL,
    badge_color VARCHAR(20) NOT NULL DEFAULT 'primary',
    icon_class VARCHAR(50) NOT NULL DEFAULT 'fa-users',
    sort_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_school_group_type_code UNIQUE (school_id, code)
);

CREATE INDEX idx_school_group_types_school ON school_group_types(school_id);

INSERT INTO schools (id, name, short_name, city, school_type, curator_label, group_label, lesson_label, default_teaching_format, max_grade, is_active)
VALUES (1, 'Спеціалізована школа № 115', 'СШ № 115', 'Київ', 'GENERAL', 'Класний керівник', 'Клас / Підгрупа', 'Урок', 'GROUP', 12, TRUE);

SELECT setval(
    pg_get_serial_sequence('schools', 'id'),
    COALESCE((SELECT MAX(id) FROM schools), 1),
    true
);

INSERT INTO school_lesson_types (school_id, code, name, short_name, badge_color, icon_class, weight, is_summary, sort_order, is_active) VALUES
(1, 'LESSON', 'Поточний урок', 'Урок', 'primary', 'fa-book-open', 1.0, FALSE, 1, TRUE),
(1, 'LAB', 'Лабораторна / Практична', 'Лаб./Пр.', 'info', 'fa-flask', 1.0, FALSE, 2, TRUE),
(1, 'TEST', 'Контрольна / Самостійна', 'Контр.', 'danger', 'fa-file-pen', 1.5, FALSE, 3, TRUE),
(1, 'THEMATIC', 'Тематична оцінка', 'Темат.', 'warning', 'fa-layer-group', 2.0, TRUE, 4, TRUE),
(1, 'SEMESTER', 'Семестрова оцінка', 'Семестр.', 'success', 'fa-award', 2.0, TRUE, 5, TRUE);

INSERT INTO school_group_types (school_id, code, name, badge_color, icon_class, sort_order, is_active) VALUES
(1, 'CLASS', 'Навчальний клас', 'primary', 'fa-school', 1, TRUE),
(1, 'SUBGROUP', 'Підгрупа', 'info', 'fa-user-friends', 2, TRUE),
(1, 'ELECTIVE', 'Факультатив / Гурток', 'warning', 'fa-star', 3, TRUE);

ALTER TABLE users
    ADD COLUMN school_id INT REFERENCES schools(id) ON DELETE CASCADE;

UPDATE users
SET school_id = 1
WHERE school_id IS NULL
  AND role <> 'SUPER_ADMIN';

CREATE INDEX idx_users_school ON users(school_id);

ALTER TABLE subjects
    ADD COLUMN school_id INT REFERENCES schools(id) ON DELETE CASCADE;

UPDATE subjects SET school_id = 1 WHERE school_id IS NULL;
ALTER TABLE subjects ALTER COLUMN school_id SET NOT NULL;
CREATE INDEX idx_subjects_school ON subjects(school_id);

ALTER TABLE study_groups
    ADD COLUMN school_id INT REFERENCES schools(id) ON DELETE CASCADE;

UPDATE study_groups SET school_id = 1 WHERE school_id IS NULL;
ALTER TABLE study_groups ALTER COLUMN school_id SET NOT NULL;
CREATE INDEX idx_study_groups_school ON study_groups(school_id);

ALTER TABLE study_groups DROP CONSTRAINT IF EXISTS chk_study_group_type;
ALTER TABLE study_groups ALTER COLUMN group_type TYPE VARCHAR(40);

ALTER TABLE enrollments
    ADD COLUMN school_id INT REFERENCES schools(id) ON DELETE CASCADE;

UPDATE enrollments SET school_id = 1 WHERE school_id IS NULL;
ALTER TABLE enrollments ALTER COLUMN school_id SET NOT NULL;
CREATE INDEX idx_enrollments_school ON enrollments(school_id);

ALTER TABLE audit_logs
    ADD COLUMN school_id INT REFERENCES schools(id) ON DELETE CASCADE;

UPDATE audit_logs SET school_id = 1 WHERE school_id IS NULL;
CREATE INDEX idx_audit_logs_school ON audit_logs(school_id);

ALTER TABLE lesson_records DROP CONSTRAINT IF EXISTS chk_lesson_record_grade;
ALTER TABLE lesson_records
    ADD CONSTRAINT chk_lesson_record_grade CHECK (grade IS NULL OR grade >= 1);