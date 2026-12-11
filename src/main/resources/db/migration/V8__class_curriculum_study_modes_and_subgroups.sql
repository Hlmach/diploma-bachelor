ALTER TABLE study_groups
    ADD COLUMN IF NOT EXISTS parent_group_id INTEGER NULL REFERENCES study_groups(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS subject_id INTEGER NULL REFERENCES subjects(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_study_groups_parent_group ON study_groups(parent_group_id);
CREATE INDEX IF NOT EXISTS idx_study_groups_subject ON study_groups(subject_id);

ALTER TABLE enrollments
    ADD COLUMN IF NOT EXISTS journal_order INTEGER NOT NULL DEFAULT 100;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'enrollments' AND column_name = 'study_group_id'
    ) THEN
        CREATE INDEX IF NOT EXISTS idx_enrollments_group_journal_order
            ON enrollments(study_group_id, journal_order, id);
    ELSIF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'enrollments' AND column_name = 'group_id'
    ) THEN
        CREATE INDEX IF NOT EXISTS idx_enrollments_group_journal_order
            ON enrollments(group_id, journal_order, id);
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.study_group_students') IS NULL THEN
        IF to_regclass('public.study_groups_students') IS NOT NULL THEN
            ALTER TABLE study_groups_students RENAME TO study_group_students;
        ELSIF to_regclass('public.group_students') IS NOT NULL THEN
            ALTER TABLE group_students RENAME TO study_group_students;
        ELSE
            CREATE TABLE study_group_students (
                id SERIAL PRIMARY KEY,
                group_id INTEGER NOT NULL REFERENCES study_groups(id) ON DELETE CASCADE,
                student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                study_mode VARCHAR(20) NOT NULL DEFAULT 'ONSITE',
                journal_index INTEGER,
                CONSTRAINT uq_study_group_student UNIQUE (group_id, student_id)
            );
        END IF;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'study_group_students' AND column_name = 'study_groups_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'study_group_students' AND column_name = 'group_id'
    ) THEN
        ALTER TABLE study_group_students RENAME COLUMN study_groups_id TO group_id;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'study_group_students' AND column_name = 'study_group_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'study_group_students' AND column_name = 'group_id'
    ) THEN
        ALTER TABLE study_group_students RENAME COLUMN study_group_id TO group_id;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'study_group_students' AND column_name = 'students_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'study_group_students' AND column_name = 'student_id'
    ) THEN
        ALTER TABLE study_group_students RENAME COLUMN students_id TO student_id;
    END IF;

    ALTER TABLE study_group_students
        ADD COLUMN IF NOT EXISTS id SERIAL,
        ADD COLUMN IF NOT EXISTS study_mode VARCHAR(20) NOT NULL DEFAULT 'ONSITE',
        ADD COLUMN IF NOT EXISTS journal_index INTEGER;

    IF EXISTS (
        SELECT 1 FROM pg_constraint c
        JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey)
        WHERE c.conrelid = 'public.study_group_students'::regclass
          AND c.contype = 'p'
          AND a.attname <> 'id'
    ) THEN
        EXECUTE (
            SELECT 'ALTER TABLE study_group_students DROP CONSTRAINT ' || quote_ident(conname)
            FROM pg_constraint
            WHERE conrelid = 'public.study_group_students'::regclass AND contype = 'p'
            LIMIT 1
        );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.study_group_students'::regclass AND contype = 'p'
    ) THEN
        ALTER TABLE study_group_students ADD PRIMARY KEY (id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.study_group_students'::regclass
          AND conname = 'uq_study_group_student'
    ) THEN
        ALTER TABLE study_group_students
            ADD CONSTRAINT uq_study_group_student UNIQUE (group_id, student_id);
    END IF;

    IF to_regclass('public.group_types') IS NOT NULL THEN
        INSERT INTO group_types (code, name, icon_class, badge_color, is_active)
        SELECT 'SUBGROUP', 'Підгрупа', 'fa-code-branch', 'info', TRUE
        WHERE NOT EXISTS (SELECT 1 FROM group_types WHERE code = 'SUBGROUP');
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_study_group_students_group_mode
    ON study_group_students(group_id, study_mode);