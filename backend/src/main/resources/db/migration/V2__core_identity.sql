-- V2: institutions, departments, users, roles, user_role, academic calendar (Member 1)

CREATE TABLE institutions (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name             text NOT NULL,
    code             text NOT NULL,
    address          text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz,
    CONSTRAINT ck_institutions_code CHECK (code = upper(btrim(code)) AND code <> '')
);
CREATE UNIQUE INDEX uq_institutions_code ON institutions (code) WHERE deleted_at IS NULL;

CREATE TABLE departments (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id   uuid NOT NULL REFERENCES institutions (id),
    name             text NOT NULL,
    code             text NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz,
    CONSTRAINT ck_departments_code CHECK (code = upper(btrim(code)) AND code <> '')
);
CREATE UNIQUE INDEX uq_departments_code ON departments (institution_id, code) WHERE deleted_at IS NULL;

CREATE TABLE users (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id    uuid NOT NULL REFERENCES institutions (id),
    department_id     uuid REFERENCES departments (id),
    full_name         text NOT NULL,
    email             text NOT NULL,
    password_hash     text,                      -- NULL when login is through institutional SSO
    phone             text,
    status            text NOT NULL DEFAULT 'ACTIVE',
    mfa_enabled       boolean NOT NULL DEFAULT false,
    last_login_at     timestamptz,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    updated_by        uuid,
    deleted_at        timestamptz,
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'LOCKED')),
    CONSTRAINT ck_users_email  CHECK (email = lower(btrim(email)) AND position('@' IN email) > 1)
);
CREATE UNIQUE INDEX uq_users_email ON users (institution_id, email) WHERE deleted_at IS NULL;
CREATE INDEX ix_users_department ON users (department_id);

-- users exists now: register the three tables created so far
SELECT register_table('users');
SELECT register_table('institutions');
SELECT register_table('departments');

CREATE TABLE roles (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name          text NOT NULL,
    description   text,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    updated_by    uuid,
    deleted_at    timestamptz,
    CONSTRAINT ck_roles_name CHECK (name = upper(btrim(name)) AND name <> '')
);
CREATE UNIQUE INDEX uq_roles_name ON roles (name) WHERE deleted_at IS NULL;
SELECT register_table('roles');

-- Role grants with course- and section-level scope (RBAC, Blueprint section 4)
CREATE TABLE user_role (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid NOT NULL REFERENCES users (id),
    role_id         uuid NOT NULL REFERENCES roles (id),
    scope_type      text NOT NULL DEFAULT 'GLOBAL',
    department_id   uuid REFERENCES departments (id),
    course_id       uuid,                     -- FK added in V3 (courses is created there)
    section_id      uuid,                     -- FK added in V3
    assigned_at     timestamptz NOT NULL DEFAULT now(),
    revoked_at      timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    updated_by      uuid,
    deleted_at      timestamptz,
    CONSTRAINT ck_user_role_scope CHECK (
        (scope_type = 'GLOBAL'     AND department_id IS NULL AND course_id IS NULL AND section_id IS NULL) OR
        (scope_type = 'DEPARTMENT' AND department_id IS NOT NULL AND course_id IS NULL AND section_id IS NULL) OR
        (scope_type = 'COURSE'     AND course_id IS NOT NULL AND section_id IS NULL) OR
        (scope_type = 'SECTION'    AND course_id IS NOT NULL AND section_id IS NOT NULL))
);
CREATE UNIQUE INDEX uq_user_role_grant ON user_role (user_id, role_id, scope_type, department_id, course_id, section_id)
    NULLS NOT DISTINCT WHERE deleted_at IS NULL;
CREATE INDEX ix_user_role_user ON user_role (user_id) WHERE deleted_at IS NULL;
SELECT register_table('user_role');

CREATE TABLE academic_years (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id   uuid NOT NULL REFERENCES institutions (id),
    year_name        text NOT NULL,                       -- e.g. 2025-26
    start_date       date NOT NULL,
    end_date         date NOT NULL,
    status           text NOT NULL DEFAULT 'UPCOMING',
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz,
    CONSTRAINT ck_academic_years_status CHECK (status IN ('UPCOMING', 'ACTIVE', 'COMPLETED')),
    CONSTRAINT ck_academic_years_dates  CHECK (end_date > start_date)
);
CREATE UNIQUE INDEX uq_academic_years_name ON academic_years (institution_id, year_name) WHERE deleted_at IS NULL;
SELECT register_table('academic_years');

CREATE TABLE semesters (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_number    smallint NOT NULL,
    start_date         date,
    end_date           date,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz,
    CONSTRAINT ck_semesters_number CHECK (semester_number BETWEEN 1 AND 12),
    CONSTRAINT ck_semesters_dates  CHECK (end_date IS NULL OR start_date IS NULL OR end_date > start_date)
);
CREATE UNIQUE INDEX uq_semesters_number ON semesters (academic_year_id, semester_number) WHERE deleted_at IS NULL;
SELECT register_table('semesters');

CREATE TABLE sections (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id      uuid NOT NULL REFERENCES departments (id),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_id        uuid NOT NULL REFERENCES semesters (id),
    section_name       text NOT NULL,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz
);
CREATE UNIQUE INDEX uq_sections_name ON sections (department_id, academic_year_id, semester_id, section_name)
    WHERE deleted_at IS NULL;
SELECT register_table('sections');
