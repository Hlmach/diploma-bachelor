CREATE TABLE Users (
    id SERIAL PRIMARY KEY,
    username VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL,
    specialization VARCHAR(255),
    phone_number VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE Subjects (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255)
);

CREATE TABLE Enrollments (
    id SERIAL PRIMARY KEY,
    student_id INT REFERENCES Users(id),
    teacher_id INT REFERENCES Users(id),
    subject_id INT REFERENCES Subjects(id)
);

CREATE TABLE Lessons (
    id SERIAL PRIMARY KEY,
    enrollment_id INT REFERENCES Enrollments(id),
    lesson_date TIMESTAMP,
    lesson_type VARCHAR(255) DEFAULT 'PRACTICAL',
    topic VARCHAR(255),
    homework VARCHAR(255),
    grade INT,
    is_present BOOLEAN DEFAULT TRUE
);

CREATE TABLE Parent_Student_Links (
    id SERIAL PRIMARY KEY,
    parent_id INT NOT NULL REFERENCES Users(id),
    student_id INT NOT NULL REFERENCES Users(id)
);

INSERT INTO Users (username, password, full_name, role, is_active)
VALUES ('admin', 'admin123', 'Головний Адміністратор', 'ADMIN', true);

CREATE TABLE audit_logs (
    id SERIAL PRIMARY KEY,
    message VARCHAR(500) NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE notifications (
    id SERIAL PRIMARY KEY,
    user_id INT NOT NULL REFERENCES Users(id) ON DELETE CASCADE,
    message VARCHAR(500) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL
);