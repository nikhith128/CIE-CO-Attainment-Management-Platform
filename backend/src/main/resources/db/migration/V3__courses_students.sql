-- V3: courses, outcomes, students, enrollments (Member 1)

CREATE TABLE courses (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id       uuid NOT NULL REFERENCES departments (id),
    course_code         text NOT NULL,
    course_name         text NOT NULL,
    credits             numeric(4,2) NOT NULL DEFAULT 0,
    course_type         text,
    expected_co_count   smallint,                 -- informational only; the real list is course_outcomes (5 or 6 is configurable)
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    updated_by          uuid,
    deleted_at          timestamptz,
    CONSTRAINT ck_courses_credits  CHECK (credits >= 0),
    CONSTRAINT ck_courses_co_count CHECK (expected_co_count IS NULL OR expected_co_count BETWEEN 1 AND 20)
);
CREATE UNIQUE INDEX uq_courses_code ON courses (department_id, course_code) WHERE deleted_at IS NULL;
SELECT register_table('courses');

-- scoped role grants can now point at courses and sections
ALTER TABLE user_role ADD CONSTRAINT fk_user_role_course  FOREIGN KEY (course_id)  REFERENCES courses (id);
ALTER TABLE user_role ADD CONSTRAINT fk_user_role_section FOREIGN KEY (section_id) REFERENCES sections (id);

CREATE TABLE course_faculty (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    course_id          uuid NOT NULL REFERENCES courses (id),
    faculty_user_id    uuid NOT NULL REFERENCES users (id),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_id        uuid NOT NULL REFERENCES semesters (id),
    section_id         uuid REFERENCES sections (id),
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz
);
CREATE UNIQUE INDEX uq_course_faculty ON course_faculty
    (course_id, faculty_user_id, academic_year_id, semester_id, section_id) NULLS NOT DISTINCT
    WHERE deleted_at IS NULL;
CREATE INDEX ix_course_faculty_user ON course_faculty (faculty_user_id) WHERE deleted_at IS NULL;
SELECT register_table('course_faculty');

-- Number and labels of COs are rows, not columns: 5 or 6 (or any count) per course
CREATE TABLE course_outcomes (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    course_id        uuid NOT NULL REFERENCES courses (id),
    co_number        smallint NOT NULL,           -- 1, 2, 3 ... used for ordering and the Excel "CO identifier row"
    co_code          text NOT NULL,               -- display label, e.g. CO1
    statement        text NOT NULL,
    target_value     numeric(5,2),                -- optional course override of the policy target
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz,
    CONSTRAINT ck_course_outcomes_number CHECK (co_number BETWEEN 1 AND 20),
    CONSTRAINT ck_course_outcomes_target CHECK (target_value IS NULL OR target_value BETWEEN 0 AND 100)
);
CREATE UNIQUE INDEX uq_course_outcomes_code   ON course_outcomes (course_id, co_code)   WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_course_outcomes_number ON course_outcomes (course_id, co_number) WHERE deleted_at IS NULL;
SELECT register_table('course_outcomes');

CREATE TABLE program_outcomes (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id   uuid NOT NULL REFERENCES institutions (id),
    po_code          text NOT NULL,               -- PO1 ... PO12
    title            text,                        -- e.g. Apply Knowledge
    statement        text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz
);
CREATE UNIQUE INDEX uq_program_outcomes_code ON program_outcomes (institution_id, po_code) WHERE deleted_at IS NULL;
SELECT register_table('program_outcomes');

CREATE TABLE program_specific_outcomes (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id    uuid NOT NULL REFERENCES departments (id),
    pso_code         text NOT NULL,               -- PSO1 ... PSO3
    title            text,
    statement        text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz
);
CREATE UNIQUE INDEX uq_pso_code ON program_specific_outcomes (department_id, pso_code) WHERE deleted_at IS NULL;
SELECT register_table('program_specific_outcomes');

-- Students are identified by USN. Marks always link to students.id, never to row position or name.
CREATE TABLE students (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id       uuid NOT NULL REFERENCES institutions (id),
    department_id        uuid NOT NULL REFERENCES departments (id),
    user_id              uuid REFERENCES users (id),     -- optional: students may log in in phase 1
    usn                  text NOT NULL,
    full_name            text NOT NULL,
    email                text,
    admission_year       smallint,
    current_semester_id  uuid REFERENCES semesters (id),
    status               text NOT NULL DEFAULT 'ACTIVE',
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    updated_by           uuid,
    deleted_at           timestamptz,
    CONSTRAINT ck_students_usn    CHECK (usn = upper(btrim(usn)) AND usn <> ''),   -- normalised USN
    CONSTRAINT ck_students_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'DETAINED', 'GRADUATED'))
);
-- Duplicate USN is rejected. Scope = institution; to make it institution-group-wide later,
-- change this single index (policy decision, Blueprint section 8).
CREATE UNIQUE INDEX uq_students_usn ON students (institution_id, usn) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_students_user ON students (user_id) WHERE user_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX ix_students_department ON students (department_id);
SELECT register_table('students');

CREATE TABLE enrollments (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id         uuid NOT NULL REFERENCES students (id),
    course_id          uuid NOT NULL REFERENCES courses (id),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_id        uuid NOT NULL REFERENCES semesters (id),
    section_id         uuid REFERENCES sections (id),
    enrollment_date    date,
    status             text NOT NULL DEFAULT 'ACTIVE',
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz,
    CONSTRAINT ck_enrollments_status CHECK (status IN ('ACTIVE', 'DROPPED', 'COMPLETED'))
);
-- Duplicate enrollment is rejected
CREATE UNIQUE INDEX uq_enrollments ON enrollments (student_id, course_id, academic_year_id, semester_id)
    WHERE deleted_at IS NULL;
CREATE INDEX ix_enrollments_course ON enrollments (course_id, academic_year_id, semester_id, section_id)
    WHERE deleted_at IS NULL;
SELECT register_table('enrollments');
