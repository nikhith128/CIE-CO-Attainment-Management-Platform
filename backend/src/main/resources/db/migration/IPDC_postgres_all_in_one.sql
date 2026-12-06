-- ===== V1__conventions_and_helpers.sql =====
-- V1: shared conventions, extensions and helper functions (Member 1)
-- Target: PostgreSQL 15+ (uses UNIQUE ... NULLS NOT DISTINCT, built-in gen_random_uuid()).
-- Conventions: see docs/CONVENTIONS.md

CREATE EXTENSION IF NOT EXISTS btree_gist;   -- for non-overlapping effective-date ranges

-- Keeps updated_at / updated_by current on every table.
-- The backend sets  SET LOCAL app.user_id = '<uuid>'  at the start of each transaction.
CREATE OR REPLACE FUNCTION set_audit_columns() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_user uuid := NULLIF(current_setting('app.user_id', true), '')::uuid;
BEGIN
    IF TG_OP = 'INSERT' THEN
        NEW.created_at := COALESCE(NEW.created_at, now());
        NEW.updated_at := NEW.created_at;
        NEW.updated_by := COALESCE(NEW.updated_by, v_user);
    ELSE
        NEW.created_at := OLD.created_at;
        NEW.updated_at := now();
        NEW.updated_by := COALESCE(v_user, NEW.updated_by);
    END IF;
    RETURN NEW;
END $$;

-- Append-only / history tables: rows may never be deleted, and only the columns
-- listed in the trigger arguments may change (for example superseded_at).
CREATE OR REPLACE FUNCTION enforce_append_only() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_mutable text[] := ARRAY['updated_at', 'updated_by'] || TG_ARGV;
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION '% is append-only: rows cannot be deleted (history must be kept)', TG_TABLE_NAME
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF (to_jsonb(NEW) - v_mutable) IS DISTINCT FROM (to_jsonb(OLD) - v_mutable) THEN
        RAISE EXCEPTION '% is append-only: create a new version instead of editing a row', TG_TABLE_NAME
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

-- Registers a table with the shared conventions:
--   * FK updated_by -> users(id)
--   * set_audit_columns trigger
-- Every table calls this once, right after CREATE TABLE.
-- (users must already exist; institutions/departments are registered in V2 after users.)
CREATE OR REPLACE FUNCTION register_table(p_table regclass) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    v_name text := p_table::text;
BEGIN
    EXECUTE format(
        'ALTER TABLE %s ADD CONSTRAINT %I FOREIGN KEY (updated_by) REFERENCES users(id)',
        v_name, 'fk_' || replace(v_name, '"', '') || '_updated_by');
    EXECUTE format(
        'CREATE TRIGGER trg_%s_audit_cols BEFORE INSERT OR UPDATE ON %s
         FOR EACH ROW EXECUTE FUNCTION set_audit_columns()',
        replace(v_name, '"', ''), v_name);
END $$;

-- Makes a table append-only (history tables). Extra arguments = columns that may still change.
CREATE OR REPLACE FUNCTION make_append_only(p_table regclass, VARIADIC p_mutable text[] DEFAULT ARRAY[]::text[])
RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format(
        'CREATE TRIGGER trg_%s_append_only BEFORE UPDATE OR DELETE ON %s
         FOR EACH ROW EXECUTE FUNCTION enforce_append_only(%s)',
        replace(p_table::text, '"', ''), p_table::text,
        COALESCE((SELECT string_agg(quote_literal(c), ',') FROM unnest(p_mutable) c), ''));
END $$;

-- ===== V2__core_identity.sql =====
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

-- ===== V3__courses_students.sql =====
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

-- ===== V4__audit_and_survey.sql =====
-- V4: audit log and course-end survey tables (Member 1)

-- ---------------------------------------------------------------- audit_logs
CREATE TABLE audit_logs (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id   uuid REFERENCES institutions (id),
    user_id          uuid REFERENCES users (id),
    occurred_at      timestamptz NOT NULL DEFAULT now(),
    entity_name      text NOT NULL,                  -- table or business entity changed
    entity_id        uuid,
    action_type      text NOT NULL,
    before_values    jsonb,
    after_values     jsonb,
    reason           text,                           -- why the change was made (required for locked or published data)
    ip_address       inet,
    user_agent       text,
    request_id       text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    CONSTRAINT ck_audit_logs_action CHECK (action_type IN
        ('INSERT','UPDATE','DELETE','SOFT_DELETE','LOGIN','LOGOUT','IMPORT','PUBLISH','LOCK','UNLOCK','APPROVE','EXPORT','OTHER'))
);
CREATE INDEX ix_audit_entity ON audit_logs (entity_name, entity_id, occurred_at DESC);
CREATE INDEX ix_audit_user   ON audit_logs (user_id, occurred_at DESC);
CREATE INDEX ix_audit_time   ON audit_logs (occurred_at DESC);
SELECT register_table('audit_logs');
SELECT make_append_only('audit_logs');

-- Optional database-level audit for the tables where a silent change would hurt most.
-- The backend passes context with:  SET LOCAL app.user_id / app.reason / app.institution_id / app.request_id
CREATE OR REPLACE FUNCTION audit_row_change() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_new    jsonb := CASE WHEN TG_OP = 'DELETE' THEN NULL ELSE to_jsonb(NEW) END;
    v_old    jsonb := CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE to_jsonb(OLD) END;
    v_row    jsonb := COALESCE(v_new, v_old);
    v_action text  := TG_OP;
BEGIN
    IF TG_OP = 'UPDATE' AND (v_old->>'deleted_at') IS NULL AND (v_new->>'deleted_at') IS NOT NULL THEN
        v_action := 'SOFT_DELETE';
    END IF;
    -- skip no-op updates (only audit bookkeeping columns changed)
    IF TG_OP = 'UPDATE' AND (v_new - 'updated_at' - 'updated_by') = (v_old - 'updated_at' - 'updated_by') THEN
        RETURN NEW;
    END IF;
    INSERT INTO audit_logs (institution_id, user_id, entity_name, entity_id, action_type,
                            before_values, after_values, reason, request_id)
    VALUES (COALESCE(NULLIF(current_setting('app.institution_id', true), '')::uuid, (v_row->>'institution_id')::uuid),
            NULLIF(current_setting('app.user_id', true), '')::uuid,
            TG_TABLE_NAME, (v_row->>'id')::uuid, v_action, v_old, v_new,
            NULLIF(current_setting('app.reason', true), ''),
            NULLIF(current_setting('app.request_id', true), ''));
    RETURN COALESCE(NEW, OLD);
END $$;

CREATE OR REPLACE FUNCTION attach_row_audit(p_table regclass) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('CREATE TRIGGER trg_%s_row_audit AFTER INSERT OR UPDATE OR DELETE ON %s
                    FOR EACH ROW EXECUTE FUNCTION audit_row_change()',
                   replace(p_table::text, '"', ''), p_table::text);
END $$;

SELECT attach_row_audit('students');
SELECT attach_row_audit('enrollments');
SELECT attach_row_audit('user_role');
SELECT attach_row_audit('course_outcomes');

-- ------------------------------------------------------------ survey_templates
-- One table holds both system/institution default templates (course_id NULL) and the
-- course-specific surveys cloned from them (course_id set, response window set).
CREATE TABLE survey_templates (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id       uuid REFERENCES institutions (id),   -- NULL = system default template
    parent_template_id   uuid REFERENCES survey_templates (id),
    course_id            uuid REFERENCES courses (id),
    academic_year_id     uuid REFERENCES academic_years (id),
    semester_id          uuid REFERENCES semesters (id),
    section_id           uuid REFERENCES sections (id),
    name                 text NOT NULL,
    description          text,
    version_no           integer NOT NULL DEFAULT 1,
    status               text NOT NULL DEFAULT 'DRAFT',
    anonymity_mode       text NOT NULL DEFAULT 'NAMED',
    rating_scale         jsonb NOT NULL DEFAULT '[]'::jsonb,   -- [{"value":0,"label":"Zero (No Ability)"}, ...]
    opens_at             timestamptz,
    closes_at            timestamptz,
    is_default           boolean NOT NULL DEFAULT false,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    updated_by           uuid,
    deleted_at           timestamptz,
    CONSTRAINT ck_survey_templates_status    CHECK (status IN ('DRAFT','PUBLISHED','CLOSED','ARCHIVED')),
    CONSTRAINT ck_survey_templates_anonymity CHECK (anonymity_mode IN ('NAMED','ANONYMOUS')),
    CONSTRAINT ck_survey_templates_window    CHECK (closes_at IS NULL OR opens_at IS NULL OR closes_at > opens_at),
    CONSTRAINT ck_survey_templates_scale     CHECK (jsonb_typeof(rating_scale) = 'array'),
    CONSTRAINT ck_survey_templates_course    CHECK (is_default = false OR course_id IS NULL),
    CONSTRAINT ck_survey_templates_semester  CHECK (semester_id IS NULL OR academic_year_id IS NOT NULL)
);
CREATE UNIQUE INDEX uq_survey_templates_name ON survey_templates
    (institution_id, name, version_no, course_id, academic_year_id, semester_id, section_id) NULLS NOT DISTINCT
    WHERE deleted_at IS NULL;
CREATE INDEX ix_survey_templates_course ON survey_templates (course_id, academic_year_id, semester_id)
    WHERE deleted_at IS NULL;
SELECT register_table('survey_templates');

CREATE TABLE survey_questions (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id            uuid NOT NULL REFERENCES survey_templates (id),
    sequence_no            smallint NOT NULL,
    question_text          text NOT NULL,
    question_type          text NOT NULL DEFAULT 'RATING',
    course_outcome_id      uuid REFERENCES course_outcomes (id),  -- CO this question measures (indirect attainment)
    options                jsonb,                                  -- choices for MCQ questions
    is_required            boolean NOT NULL DEFAULT true,
    counted_rating_values  smallint[],        -- ratings counted in the numerator; NULL = all. Q6 anomaly lives here (Blueprint section 14)
    include_in_attainment  boolean NOT NULL DEFAULT true,
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now(),
    updated_by             uuid,
    deleted_at             timestamptz,
    CONSTRAINT ck_survey_questions_type CHECK (question_type IN ('RATING','TEXT','MCQ','YES_NO')),
    CONSTRAINT ck_survey_questions_seq  CHECK (sequence_no > 0)
);
CREATE UNIQUE INDEX uq_survey_questions_seq ON survey_questions (template_id, sequence_no) WHERE deleted_at IS NULL;
SELECT register_table('survey_questions');

-- Participation ledger: WHO has answered (duplicate-response control).
-- Deliberately has no link to survey_responses.submission_id, so ANONYMOUS answers cannot be traced back.
CREATE TABLE survey_respondents (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id    uuid NOT NULL REFERENCES survey_templates (id),
    student_id     uuid NOT NULL REFERENCES students (id),
    submitted_at   timestamptz NOT NULL DEFAULT now(),
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    updated_by     uuid,
    CONSTRAINT uq_survey_respondents UNIQUE (template_id, student_id)
);
SELECT register_table('survey_respondents');

-- Answers: one row per question answered. student_id is filled only for NAMED surveys.
CREATE TABLE survey_responses (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id        uuid NOT NULL REFERENCES survey_templates (id),
    survey_question_id uuid NOT NULL REFERENCES survey_questions (id),
    submission_id      uuid NOT NULL,           -- groups the answers of one submission (random, not derived from the student)
    student_id         uuid REFERENCES students (id),
    rating_value       smallint,
    text_value         text,
    choice_value       text,
    submitted_at       timestamptz NOT NULL DEFAULT now(),
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    CONSTRAINT ck_survey_responses_value CHECK (rating_value IS NOT NULL OR text_value IS NOT NULL OR choice_value IS NOT NULL),
    CONSTRAINT ck_survey_responses_rating CHECK (rating_value IS NULL OR rating_value BETWEEN 0 AND 10)
);
-- one answer per question per submission
CREATE UNIQUE INDEX uq_survey_responses_submission ON survey_responses (submission_id, survey_question_id);
-- NAMED mode: a student cannot answer the same question twice
CREATE UNIQUE INDEX uq_survey_responses_named ON survey_responses (template_id, survey_question_id, student_id)
    WHERE student_id IS NOT NULL;
CREATE INDEX ix_survey_responses_template ON survey_responses (template_id, survey_question_id);
SELECT register_table('survey_responses');

-- Keeps answers consistent with the template: question belongs to the template, ANONYMOUS stores no
-- student, NAMED requires one, and answers arrive only inside the response window.
CREATE OR REPLACE FUNCTION check_survey_response() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    t survey_templates%ROWTYPE;
BEGIN
    SELECT * INTO t FROM survey_templates WHERE id = NEW.template_id;
    IF NOT EXISTS (SELECT 1 FROM survey_questions q WHERE q.id = NEW.survey_question_id AND q.template_id = NEW.template_id) THEN
        RAISE EXCEPTION 'survey question % does not belong to survey template %', NEW.survey_question_id, NEW.template_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF t.anonymity_mode = 'ANONYMOUS' AND NEW.student_id IS NOT NULL THEN
        RAISE EXCEPTION 'anonymous survey: student_id must be NULL in survey_responses'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF t.anonymity_mode = 'NAMED' AND NEW.student_id IS NULL THEN
        RAISE EXCEPTION 'named survey: student_id is required in survey_responses'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF TG_OP = 'INSERT' AND t.status <> 'PUBLISHED' THEN
        RAISE EXCEPTION 'survey is % and is not accepting responses', t.status
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF TG_OP = 'INSERT' AND ((t.opens_at IS NOT NULL AND now() < t.opens_at) OR (t.closes_at IS NOT NULL AND now() > t.closes_at)) THEN
        RAISE EXCEPTION 'survey response window is closed'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_survey_responses_check BEFORE INSERT OR UPDATE ON survey_responses
    FOR EACH ROW EXECUTE FUNCTION check_survey_response();

-- ===== V5__assessments_marks.sql =====
-- V5: assessment configuration, questions, choice groups, marks, attendance, import jobs (Member 2)

-- assessment_config: versioned assessment templates (CIE-I/II/III are rows here, not code).
-- institution_id NULL = system default template shipped with the product.
CREATE TABLE assessment_config (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id      uuid REFERENCES institutions (id),
    course_id           uuid REFERENCES courses (id),          -- NULL = reusable across courses
    config_name         text NOT NULL,                          -- e.g. CIE-I standard
    assessment_type     text NOT NULL,                          -- CIE_I, CIE_II, CIE_III, ASSIGNMENT, ...
    assessment_category text NOT NULL DEFAULT 'FORMATIVE',
    version_no          integer NOT NULL DEFAULT 1,
    max_marks           numeric(8,2) NOT NULL,                  -- displayed total, e.g. 50 or 25
    weightage           numeric(5,2),
    structure           jsonb NOT NULL DEFAULT '{}'::jsonb,     -- blueprint of groups/options/questions used to build an assessment
    effective_from      date NOT NULL DEFAULT current_date,
    superseded_at       timestamptz,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    updated_by          uuid,
    deleted_at          timestamptz,
    CONSTRAINT ck_assessment_config_max      CHECK (max_marks > 0),
    CONSTRAINT ck_assessment_config_weight   CHECK (weightage IS NULL OR weightage BETWEEN 0 AND 100),
    CONSTRAINT ck_assessment_config_category CHECK (assessment_category IN ('FORMATIVE','SUMMATIVE')),
    CONSTRAINT ck_assessment_config_version  CHECK (version_no >= 1),
    CONSTRAINT ck_assessment_config_structure CHECK (jsonb_typeof(structure) = 'object')
);
CREATE UNIQUE INDEX uq_assessment_config_version ON assessment_config
    (institution_id, course_id, config_name, version_no) NULLS NOT DISTINCT WHERE deleted_at IS NULL;
SELECT register_table('assessment_config');
-- a configuration version is never edited once created; only closed (superseded_at) or soft-deleted
SELECT make_append_only('assessment_config', 'superseded_at', 'deleted_at');

CREATE TABLE assessments (
    id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    course_id             uuid NOT NULL REFERENCES courses (id),
    academic_year_id      uuid NOT NULL REFERENCES academic_years (id),
    semester_id           uuid NOT NULL REFERENCES semesters (id),
    section_id            uuid REFERENCES sections (id),
    config_id             uuid REFERENCES assessment_config (id),   -- template/configuration version used
    parent_assessment_id  uuid REFERENCES assessments (id),         -- components, e.g. assignments A1-A5 under one parent
    assessment_type       text NOT NULL,
    assessment_category   text NOT NULL DEFAULT 'FORMATIVE',
    assessment_name       text NOT NULL,
    component_label       text,
    assessment_date       date,
    status                text NOT NULL DEFAULT 'DRAFT',
    max_marks             numeric(8,2) NOT NULL,                     -- marks the assessment is counted out of (e.g. 50, 25)
    weightage             numeric(5,2),
    choice_rule           jsonb NOT NULL DEFAULT '{}'::jsonb,         -- free-form extra rules the group table cannot express
    locked_at             timestamptz,
    published_at          timestamptz,
    created_at            timestamptz NOT NULL DEFAULT now(),
    updated_at            timestamptz NOT NULL DEFAULT now(),
    updated_by            uuid,
    deleted_at            timestamptz,
    CONSTRAINT ck_assessments_max      CHECK (max_marks > 0),
    CONSTRAINT ck_assessments_weight   CHECK (weightage IS NULL OR weightage BETWEEN 0 AND 100),
    CONSTRAINT ck_assessments_category CHECK (assessment_category IN ('FORMATIVE','SUMMATIVE')),
    CONSTRAINT ck_assessments_status   CHECK (status IN ('DRAFT','PUBLISHED','LOCKED','ARCHIVED')),
    CONSTRAINT ck_assessments_locked   CHECK (status <> 'LOCKED' OR locked_at IS NOT NULL),
    CONSTRAINT ck_assessments_parent   CHECK (parent_assessment_id IS NULL OR parent_assessment_id <> id)
);
CREATE UNIQUE INDEX uq_assessments_name ON assessments
    (course_id, academic_year_id, semester_id, section_id, assessment_name) NULLS NOT DISTINCT
    WHERE deleted_at IS NULL;
SELECT register_table('assessments');

-- Choice groups: best-of / mandatory / all / custom selection. A group has "options" (bundles of questions);
-- BEST_OF counts the pick_count options with the highest sums (CIE-I: higher of Q1 bundle vs Q2 bundle).
CREATE TABLE question_choice_groups (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assessment_id    uuid NOT NULL REFERENCES assessments (id),
    group_no         smallint NOT NULL,
    group_name       text NOT NULL,
    selection_rule   text NOT NULL,
    pick_count       smallint,                      -- how many options count (BEST_OF)
    rule_definition  jsonb NOT NULL DEFAULT '{}'::jsonb,   -- parameters for CUSTOM rules
    instructions     text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz,
    CONSTRAINT ck_choice_groups_rule  CHECK (selection_rule IN ('BEST_OF','MANDATORY','ALL','CUSTOM')),
    CONSTRAINT ck_choice_groups_pick  CHECK ((selection_rule = 'BEST_OF' AND pick_count >= 1) OR (selection_rule <> 'BEST_OF')),
    CONSTRAINT uq_choice_groups_assessment UNIQUE (id, assessment_id)
);
CREATE UNIQUE INDEX uq_choice_groups_no ON question_choice_groups (assessment_id, group_no) WHERE deleted_at IS NULL;
SELECT register_table('question_choice_groups');

CREATE TABLE assessment_questions (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assessment_id      uuid NOT NULL REFERENCES assessments (id),
    choice_group_id    uuid,
    option_key         text,                         -- bundle inside the group, e.g. Q1 / Q2
    sequence_no        smallint NOT NULL,
    question_label     text NOT NULL,                -- 1a, 1b, 2c ...
    main_question_no   smallint,
    sub_label          text,
    question_text      text,
    max_marks          numeric(8,2) NOT NULL,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz,
    CONSTRAINT ck_assessment_questions_max CHECK (max_marks > 0),
    CONSTRAINT ck_assessment_questions_seq CHECK (sequence_no > 0),
    CONSTRAINT ck_assessment_questions_option CHECK (choice_group_id IS NULL OR option_key IS NOT NULL),
    -- group must belong to the same assessment
    CONSTRAINT fk_assessment_questions_group FOREIGN KEY (choice_group_id, assessment_id)
        REFERENCES question_choice_groups (id, assessment_id),
    CONSTRAINT uq_assessment_questions_assessment UNIQUE (id, assessment_id)
);
CREATE UNIQUE INDEX uq_assessment_questions_seq   ON assessment_questions (assessment_id, sequence_no)    WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_assessment_questions_label ON assessment_questions (assessment_id, question_label) WHERE deleted_at IS NULL;
CREATE INDEX ix_assessment_questions_group ON assessment_questions (choice_group_id) WHERE choice_group_id IS NOT NULL;
SELECT register_table('assessment_questions');

-- import_jobs: one row per uploaded file; idempotency_key makes retries safe
CREATE TABLE import_jobs (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id    uuid NOT NULL REFERENCES institutions (id),
    course_id         uuid REFERENCES courses (id),
    assessment_id     uuid REFERENCES assessments (id),
    uploaded_by       uuid REFERENCES users (id),
    import_type       text NOT NULL,
    file_name         text NOT NULL,
    file_type         text,
    file_size_bytes   bigint,
    file_hash         text,                         -- SHA-256 of the uploaded file
    storage_key       text,                         -- object-storage location of the source file
    sheet_name        text,
    idempotency_key   text,
    status            text NOT NULL DEFAULT 'PENDING',
    total_rows        integer NOT NULL DEFAULT 0,
    successful_rows   integer NOT NULL DEFAULT 0,
    warning_rows      integer NOT NULL DEFAULT 0,
    failed_rows       integer NOT NULL DEFAULT 0,
    error_summary     jsonb,
    source_metadata   jsonb,
    started_at        timestamptz,
    completed_at      timestamptz,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    updated_by        uuid,
    CONSTRAINT ck_import_jobs_type   CHECK (import_type IN
        ('ROSTER','CIE_MARKS','WORKBOOK','CO_MAPPING','CO_PO_MAPPING','SURVEY','ATTENDANCE','OTHER')),
    CONSTRAINT ck_import_jobs_status CHECK (status IN
        ('PENDING','VALIDATING','PREVIEW','CONFIRMED','PROCESSING','COMPLETED','FAILED','CANCELLED')),
    CONSTRAINT ck_import_jobs_rows   CHECK (total_rows >= 0 AND successful_rows >= 0 AND warning_rows >= 0 AND failed_rows >= 0
                                            AND successful_rows + failed_rows <= total_rows),
    CONSTRAINT ck_import_jobs_done   CHECK (completed_at IS NULL OR started_at IS NULL OR completed_at >= started_at)
);
CREATE UNIQUE INDEX uq_import_jobs_idem ON import_jobs (institution_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX ix_import_jobs_status ON import_jobs (institution_id, status, created_at DESC);
CREATE INDEX ix_import_jobs_hash   ON import_jobs (file_hash) WHERE file_hash IS NOT NULL;
SELECT register_table('import_jobs');

-- student_marks: missing vs zero vs absent are distinct:
--   no row / row soft-deleted ........ missing (not entered)
--   ENTERED with obtained_marks = 0 .. a real zero
--   ABSENT / WITHHELD / EXEMPT ....... status with obtained_marks NULL
-- How each status counts in a denominator is a calculation-policy decision (see calculation_policy_versions).
CREATE TABLE student_marks (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id       uuid NOT NULL REFERENCES students (id),
    assessment_id    uuid NOT NULL REFERENCES assessments (id),
    question_id      uuid NOT NULL,
    obtained_marks   numeric(8,2),
    max_marks        numeric(8,2) NOT NULL,          -- question max at the time of entry (normalised, never recomputed)
    mark_status      text NOT NULL DEFAULT 'ENTERED',
    entry_source     text NOT NULL DEFAULT 'MANUAL',
    import_job_id    uuid REFERENCES import_jobs (id),
    remarks          text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    deleted_at       timestamptz,
    CONSTRAINT ck_student_marks_status CHECK (mark_status IN ('ENTERED','ABSENT','WITHHELD','EXEMPT')),
    CONSTRAINT ck_student_marks_source CHECK (entry_source IN ('MANUAL','IMPORT','PASTE','SYSTEM')),
    CONSTRAINT ck_student_marks_max    CHECK (max_marks > 0),
    CONSTRAINT ck_student_marks_value  CHECK (
        (mark_status = 'ENTERED' AND obtained_marks IS NOT NULL AND obtained_marks >= 0 AND obtained_marks <= max_marks) OR
        (mark_status <> 'ENTERED' AND obtained_marks IS NULL)),
    -- the question must belong to the stated assessment
    CONSTRAINT fk_student_marks_question FOREIGN KEY (question_id, assessment_id)
        REFERENCES assessment_questions (id, assessment_id)
);
-- one mark per student + assessment + question
CREATE UNIQUE INDEX uq_student_marks ON student_marks (student_id, assessment_id, question_id) WHERE deleted_at IS NULL;
SELECT register_table('student_marks');
SELECT attach_row_audit('student_marks');

-- attendance: counts only; percentage is derived
CREATE TABLE attendance (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id         uuid NOT NULL REFERENCES students (id),
    course_id          uuid NOT NULL REFERENCES courses (id),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_id        uuid NOT NULL REFERENCES semesters (id),
    assessment_id      uuid REFERENCES assessments (id),     -- the CIE the count was recorded for; NULL = whole course
    attended_classes   integer NOT NULL,
    conducted_classes  integer NOT NULL,
    attendance_percent numeric(6,2) GENERATED ALWAYS AS (
        CASE WHEN conducted_classes > 0 THEN round(attended_classes * 100.0 / conducted_classes, 2) END) STORED,
    entry_source       text NOT NULL DEFAULT 'MANUAL',
    import_job_id      uuid REFERENCES import_jobs (id),
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz,
    CONSTRAINT ck_attendance_counts CHECK (attended_classes >= 0 AND conducted_classes >= 0 AND attended_classes <= conducted_classes),
    CONSTRAINT ck_attendance_source CHECK (entry_source IN ('MANUAL','IMPORT','PASTE','SYSTEM'))
);
CREATE UNIQUE INDEX uq_attendance ON attendance (student_id, course_id, academic_year_id, semester_id, assessment_id)
    NULLS NOT DISTINCT WHERE deleted_at IS NULL;
SELECT register_table('attendance');

-- ===== V6__policy_and_mapping_versions.sql =====
-- V6: versioned calculation policy and CO mappings (Member 2)
-- Rule for every table here: history is never overwritten. A change = a new row (new version);
-- the old row is only closed (superseded_at / effective_to / status).

CREATE TABLE calculation_policy_versions (
    id                       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id           uuid NOT NULL REFERENCES institutions (id),
    version_no               integer NOT NULL,
    version_name             text NOT NULL,
    status                   text NOT NULL DEFAULT 'DRAFT',
    -- weights (percent). Workbook values: 50/50 and 90/10
    formative_weight         numeric(5,2) NOT NULL DEFAULT 50,
    summative_weight         numeric(5,2) NOT NULL DEFAULT 50,
    direct_weight            numeric(5,2) NOT NULL DEFAULT 90,
    indirect_weight          numeric(5,2) NOT NULL DEFAULT 10,
    -- targets and thresholds (percent). Workbook values: 60 and 50/60/70
    target_student_score_pct numeric(5,2) NOT NULL DEFAULT 60,
    threshold_level_1        numeric(5,2) NOT NULL DEFAULT 50,   -- below this => level 0
    threshold_level_2        numeric(5,2) NOT NULL DEFAULT 60,
    threshold_level_3        numeric(5,2) NOT NULL DEFAULT 70,
    -- rounding (Excel ROUNDUP behaviour by default)
    rounding_mode            text NOT NULL DEFAULT 'ROUNDUP',
    rounding_decimals        smallint NOT NULL DEFAULT 2,
    -- open decisions kept as configuration, not code (docs/OPEN_ITEMS.md)
    missing_mark_rule        text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    absent_mark_rule         text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    withheld_mark_rule       text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    exempt_mark_rule         text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    summative_source         jsonb NOT NULL DEFAULT '{"source":"CIE_I_SEE","max_marks":50}'::jsonb,
    po_pso_combine_rule      text NOT NULL DEFAULT 'SEPARATE',
    co_average_blank_rule    text NOT NULL DEFAULT 'EXCLUDE_BLANK',
    parameters               jsonb NOT NULL DEFAULT '{}'::jsonb,
    effective_from           date NOT NULL,
    effective_to             date,
    approved_by              uuid REFERENCES users (id),
    approved_at              timestamptz,
    notes                    text,
    created_at               timestamptz NOT NULL DEFAULT now(),
    updated_at               timestamptz NOT NULL DEFAULT now(),
    updated_by               uuid,
    deleted_at               timestamptz,
    CONSTRAINT ck_policy_status     CHECK (status IN ('DRAFT','APPROVED','RETIRED')),
    CONSTRAINT ck_policy_weights    CHECK (formative_weight >= 0 AND summative_weight >= 0 AND direct_weight >= 0 AND indirect_weight >= 0
                                           AND formative_weight + summative_weight = 100 AND direct_weight + indirect_weight = 100),
    CONSTRAINT ck_policy_target     CHECK (target_student_score_pct BETWEEN 0 AND 100),
    CONSTRAINT ck_policy_thresholds CHECK (threshold_level_1 BETWEEN 0 AND 100 AND threshold_level_1 <= threshold_level_2
                                           AND threshold_level_2 <= threshold_level_3 AND threshold_level_3 <= 100),
    CONSTRAINT ck_policy_rounding   CHECK (rounding_mode IN ('ROUNDUP','ROUND_HALF_UP','ROUND_HALF_EVEN','TRUNCATE')
                                           AND rounding_decimals BETWEEN 0 AND 6),
    CONSTRAINT ck_policy_mark_rules CHECK (
        missing_mark_rule  IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO') AND
        absent_mark_rule   IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO') AND
        withheld_mark_rule IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO') AND
        exempt_mark_rule   IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO')),
    CONSTRAINT ck_policy_po_combine CHECK (po_pso_combine_rule IN ('SEPARATE','COMBINED_WEIGHTED')),
    CONSTRAINT ck_policy_co_average CHECK (co_average_blank_rule IN ('EXCLUDE_BLANK','COUNT_AS_ZERO')),
    CONSTRAINT ck_policy_dates      CHECK (effective_to IS NULL OR effective_to > effective_from),
    CONSTRAINT ck_policy_approval   CHECK (status = 'DRAFT' OR (approved_by IS NOT NULL AND approved_at IS NOT NULL)),
    CONSTRAINT uq_policy_version UNIQUE (institution_id, version_no),
    -- approved policies of one institution never overlap in time
    CONSTRAINT ex_policy_no_overlap EXCLUDE USING gist (
        institution_id WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date)) WITH &&
    ) WHERE (status = 'APPROVED' AND deleted_at IS NULL)
);
SELECT register_table('calculation_policy_versions');

-- A DRAFT can be edited freely. Once APPROVED the numbers are frozen; only closing it is allowed.
CREATE OR REPLACE FUNCTION protect_approved_policy() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_mutable text[] := ARRAY['updated_at','updated_by','effective_to','status','notes','deleted_at'];
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'calculation_policy_versions rows cannot be deleted; retire the version instead'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF OLD.status IN ('APPROVED','RETIRED') THEN
        IF (to_jsonb(NEW) - v_mutable) IS DISTINCT FROM (to_jsonb(OLD) - v_mutable) THEN
            RAISE EXCEPTION 'approved policy version % is frozen: create a new version', OLD.version_no
                USING ERRCODE = 'integrity_constraint_violation';
        END IF;
        IF NEW.status = 'DRAFT' THEN
            RAISE EXCEPTION 'an approved policy version cannot go back to DRAFT'
                USING ERRCODE = 'integrity_constraint_violation';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_policy_protect BEFORE UPDATE OR DELETE ON calculation_policy_versions
    FOR EACH ROW EXECUTE FUNCTION protect_approved_policy();

-- Question -> CO mapping with version history.
-- Edit = insert a new row (version_no + 1, supersedes_id = old row) and close the old row.
CREATE TABLE question_co_mapping (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id        uuid NOT NULL REFERENCES assessment_questions (id),
    course_outcome_id  uuid NOT NULL REFERENCES course_outcomes (id),
    mapping_weight     numeric(6,3) NOT NULL DEFAULT 1.000,
    version_no         integer NOT NULL DEFAULT 1,
    supersedes_id      uuid REFERENCES question_co_mapping (id),
    effective_from     timestamptz NOT NULL DEFAULT now(),
    superseded_at      timestamptz,
    change_reason      text,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    CONSTRAINT ck_qcm_weight  CHECK (mapping_weight > 0),
    CONSTRAINT ck_qcm_version CHECK (version_no >= 1),
    CONSTRAINT ck_qcm_closed  CHECK (superseded_at IS NULL OR superseded_at >= effective_from)
);
-- exactly one current mapping per question + CO; every version number used once
CREATE UNIQUE INDEX uq_qcm_current ON question_co_mapping (question_id, course_outcome_id) WHERE superseded_at IS NULL;
CREATE UNIQUE INDEX uq_qcm_version ON question_co_mapping (question_id, course_outcome_id, version_no);
CREATE INDEX ix_qcm_co ON question_co_mapping (course_outcome_id) WHERE superseded_at IS NULL;
SELECT register_table('question_co_mapping');
SELECT make_append_only('question_co_mapping', 'superseded_at');

-- CO -> PO / PSO mapping, strength 0-3, versioned the same way.
CREATE TABLE co_po_mappings (
    id                          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    course_outcome_id           uuid NOT NULL REFERENCES course_outcomes (id),
    program_outcome_id          uuid REFERENCES program_outcomes (id),
    program_specific_outcome_id uuid REFERENCES program_specific_outcomes (id),
    strength                    smallint NOT NULL,
    version_no                  integer NOT NULL DEFAULT 1,
    supersedes_id               uuid REFERENCES co_po_mappings (id),
    effective_from              timestamptz NOT NULL DEFAULT now(),
    superseded_at               timestamptz,
    change_reason               text,
    created_at                  timestamptz NOT NULL DEFAULT now(),
    updated_at                  timestamptz NOT NULL DEFAULT now(),
    updated_by                  uuid,
    CONSTRAINT ck_cpm_strength CHECK (strength BETWEEN 0 AND 3),
    CONSTRAINT ck_cpm_target   CHECK ((program_outcome_id IS NULL) <> (program_specific_outcome_id IS NULL)),  -- exactly one of PO / PSO
    CONSTRAINT ck_cpm_version  CHECK (version_no >= 1),
    CONSTRAINT ck_cpm_closed   CHECK (superseded_at IS NULL OR superseded_at >= effective_from)
);
CREATE UNIQUE INDEX uq_cpm_current ON co_po_mappings
    (course_outcome_id, COALESCE(program_outcome_id, program_specific_outcome_id)) WHERE superseded_at IS NULL;
CREATE UNIQUE INDEX uq_cpm_version ON co_po_mappings
    (course_outcome_id, COALESCE(program_outcome_id, program_specific_outcome_id), version_no);
CREATE INDEX ix_cpm_co ON co_po_mappings (course_outcome_id) WHERE superseded_at IS NULL;
SELECT register_table('co_po_mappings');
SELECT make_append_only('co_po_mappings', 'superseded_at');

-- Convenience: replace a mapping with a new version in one call (closes the old row, inserts the new one).
CREATE OR REPLACE FUNCTION new_question_co_version(p_question uuid, p_co uuid, p_weight numeric, p_reason text DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql AS $$
DECLARE
    v_old question_co_mapping%ROWTYPE;
    v_new uuid;
BEGIN
    SELECT * INTO v_old FROM question_co_mapping
     WHERE question_id = p_question AND course_outcome_id = p_co AND superseded_at IS NULL FOR UPDATE;
    IF FOUND THEN
        UPDATE question_co_mapping SET superseded_at = now() WHERE id = v_old.id;
    END IF;
    INSERT INTO question_co_mapping (question_id, course_outcome_id, mapping_weight, version_no, supersedes_id, change_reason)
    VALUES (p_question, p_co, p_weight, COALESCE(v_old.version_no, 0) + 1, v_old.id, p_reason)
    RETURNING id INTO v_new;
    RETURN v_new;
END $$;

CREATE OR REPLACE FUNCTION new_co_po_version(p_co uuid, p_po uuid, p_pso uuid, p_strength smallint, p_reason text DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql AS $$
DECLARE
    v_old co_po_mappings%ROWTYPE;
    v_new uuid;
BEGIN
    SELECT * INTO v_old FROM co_po_mappings
     WHERE course_outcome_id = p_co
       AND COALESCE(program_outcome_id, program_specific_outcome_id) = COALESCE(p_po, p_pso)
       AND superseded_at IS NULL FOR UPDATE;
    IF FOUND THEN
        UPDATE co_po_mappings SET superseded_at = now() WHERE id = v_old.id;
    END IF;
    INSERT INTO co_po_mappings (course_outcome_id, program_outcome_id, program_specific_outcome_id, strength, version_no, supersedes_id, change_reason)
    VALUES (p_co, p_po, p_pso, p_strength, COALESCE(v_old.version_no, 0) + 1, v_old.id, p_reason)
    RETURNING id INTO v_new;
    RETURN v_new;
END $$;

SELECT attach_row_audit('calculation_policy_versions');
SELECT attach_row_audit('question_co_mapping');
SELECT attach_row_audit('co_po_mappings');

-- ===== V7__results.sql =====
-- V7: calculated results (Member 2). Result rows are immutable; a recalculation writes a new calculation_run_id.
-- Every row records the policy version used, and the trace holds the ids of the exact mapping rows and
-- configuration versions, so any old result can be explained later.

CREATE TABLE student_co_results (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    calculation_run_id   uuid NOT NULL,
    policy_version_id    uuid NOT NULL REFERENCES calculation_policy_versions (id),
    student_id           uuid NOT NULL REFERENCES students (id),
    course_id            uuid NOT NULL REFERENCES courses (id),
    course_outcome_id    uuid NOT NULL REFERENCES course_outcomes (id),
    academic_year_id     uuid NOT NULL REFERENCES academic_years (id),
    semester_id          uuid NOT NULL REFERENCES semesters (id),
    earned_marks         numeric(10,2) NOT NULL,
    max_marks            numeric(10,2) NOT NULL,
    percentage_exact     numeric(14,8),                   -- earned / max * 100 before rounding
    percentage           numeric(8,2),                    -- after the policy rounding rule (Excel ROUNDUP by default)
    mapped_question_count integer NOT NULL DEFAULT 0,
    explanation          jsonb NOT NULL DEFAULT '{}'::jsonb,   -- question-level evidence: question ids, mapping row ids, statuses
    calculated_at        timestamptz NOT NULL DEFAULT now(),
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    updated_by           uuid,
    CONSTRAINT ck_scr_marks CHECK (earned_marks >= 0 AND max_marks >= 0 AND earned_marks <= max_marks),
    CONSTRAINT ck_scr_pct   CHECK (percentage IS NULL OR percentage BETWEEN 0 AND 100),
    CONSTRAINT ck_scr_count CHECK (mapped_question_count >= 0),
    -- zero denominator means no percentage (not a fake 0)
    CONSTRAINT ck_scr_zero_den CHECK (max_marks > 0 OR percentage IS NULL)
);
CREATE UNIQUE INDEX uq_scr_run ON student_co_results (calculation_run_id, student_id, course_outcome_id);
CREATE INDEX ix_scr_course ON student_co_results (course_id, academic_year_id, semester_id, calculated_at DESC);
CREATE INDEX ix_scr_student ON student_co_results (student_id, course_id);
CREATE INDEX ix_scr_policy ON student_co_results (policy_version_id);
SELECT register_table('student_co_results');
SELECT make_append_only('student_co_results');

CREATE TABLE course_co_attainment (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    calculation_run_id   uuid NOT NULL,
    policy_version_id    uuid NOT NULL REFERENCES calculation_policy_versions (id),
    course_id            uuid NOT NULL REFERENCES courses (id),
    course_outcome_id    uuid NOT NULL REFERENCES course_outcomes (id),
    academic_year_id     uuid NOT NULL REFERENCES academic_years (id),
    semester_id          uuid NOT NULL REFERENCES semesters (id),
    section_id           uuid REFERENCES sections (id),
    students_counted     integer NOT NULL DEFAULT 0,
    students_meeting_target integer NOT NULL DEFAULT 0,
    formative_percent    numeric(8,2),
    formative_level      numeric(4,2),
    summative_percent    numeric(8,2),
    summative_level      numeric(4,2),
    direct_value         numeric(8,2),
    indirect_percent     numeric(8,2),
    indirect_level       numeric(4,2),
    final_value          numeric(8,2),
    calculation_trace    jsonb NOT NULL DEFAULT '{}'::jsonb,   -- inputs, intermediate values, mapping and config ids used
    calculated_at        timestamptz NOT NULL DEFAULT now(),
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    updated_by           uuid,
    CONSTRAINT ck_cca_counts CHECK (students_counted >= 0 AND students_meeting_target BETWEEN 0 AND students_counted),
    CONSTRAINT ck_cca_levels CHECK (
        (formative_level IS NULL OR formative_level BETWEEN 0 AND 3) AND
        (summative_level IS NULL OR summative_level BETWEEN 0 AND 3) AND
        (indirect_level  IS NULL OR indirect_level  BETWEEN 0 AND 3) AND
        (direct_value IS NULL OR direct_value BETWEEN 0 AND 3) AND
        (final_value  IS NULL OR final_value  BETWEEN 0 AND 3))
);
CREATE UNIQUE INDEX uq_cca_run ON course_co_attainment (calculation_run_id, course_outcome_id, section_id) NULLS NOT DISTINCT;
CREATE INDEX ix_cca_course ON course_co_attainment (course_id, academic_year_id, semester_id, calculated_at DESC);
CREATE INDEX ix_cca_policy ON course_co_attainment (policy_version_id);
SELECT register_table('course_co_attainment');
SELECT make_append_only('course_co_attainment');

CREATE TABLE po_pso_results (
    id                          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    calculation_run_id          uuid NOT NULL,
    policy_version_id           uuid NOT NULL REFERENCES calculation_policy_versions (id),
    course_id                   uuid NOT NULL REFERENCES courses (id),
    academic_year_id            uuid NOT NULL REFERENCES academic_years (id),
    semester_id                 uuid NOT NULL REFERENCES semesters (id),
    program_outcome_id          uuid REFERENCES program_outcomes (id),
    program_specific_outcome_id uuid REFERENCES program_specific_outcomes (id),
    basis                       text NOT NULL,           -- DIRECT, INDIRECT, or COMBINED (open item: allowed without redesign)
    weighted_sum                numeric(12,4) NOT NULL,
    max_weight                  numeric(10,2) NOT NULL,
    percentage                  numeric(8,2),
    grade                       numeric(6,2),
    calculation_trace           jsonb NOT NULL DEFAULT '{}'::jsonb,   -- CO values and co_po_mappings row ids used
    calculated_at               timestamptz NOT NULL DEFAULT now(),
    created_at                  timestamptz NOT NULL DEFAULT now(),
    updated_at                  timestamptz NOT NULL DEFAULT now(),
    updated_by                  uuid,
    CONSTRAINT ck_ppr_basis  CHECK (basis IN ('DIRECT','INDIRECT','COMBINED')),
    CONSTRAINT ck_ppr_target CHECK ((program_outcome_id IS NULL) <> (program_specific_outcome_id IS NULL)),
    CONSTRAINT ck_ppr_values CHECK (weighted_sum >= 0 AND max_weight >= 0),
    CONSTRAINT ck_ppr_zero_weight CHECK (max_weight > 0 OR percentage IS NULL)
);
CREATE UNIQUE INDEX uq_ppr_run ON po_pso_results
    (calculation_run_id, course_id, basis, COALESCE(program_outcome_id, program_specific_outcome_id));
CREATE INDEX ix_ppr_course ON po_pso_results (course_id, academic_year_id, semester_id, calculated_at DESC);
CREATE INDEX ix_ppr_po  ON po_pso_results (program_outcome_id) WHERE program_outcome_id IS NOT NULL;
CREATE INDEX ix_ppr_pso ON po_pso_results (program_specific_outcome_id) WHERE program_specific_outcome_id IS NOT NULL;
SELECT register_table('po_pso_results');
SELECT make_append_only('po_pso_results');

-- ===== V8__action_plans_and_snapshots.sql =====
-- V8: action plans and report snapshots (Member 2)

CREATE TABLE action_plans (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id     uuid NOT NULL REFERENCES institutions (id),
    department_id      uuid NOT NULL REFERENCES departments (id),
    course_id          uuid REFERENCES courses (id),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_id        uuid REFERENCES semesters (id),
    course_outcome_id  uuid REFERENCES course_outcomes (id),
    program_outcome_id uuid REFERENCES program_outcomes (id),
    previous_plan_id   uuid REFERENCES action_plans (id),         -- previous-year plan this one follows up
    calculation_run_id uuid,                                      -- the result run the gap came from
    title              text NOT NULL,
    target_value       numeric(8,2),
    attained_value     numeric(8,2),
    gap_value          numeric(8,2) GENERATED ALWAYS AS (target_value - attained_value) STORED,
    observation        text,
    status             text NOT NULL DEFAULT 'DRAFT',
    author_user_id     uuid REFERENCES users (id),
    reviewer_user_id   uuid REFERENCES users (id),
    reviewed_at        timestamptz,
    review_comments    text,
    ai_generated       boolean NOT NULL DEFAULT false,            -- AI text is draft-only and must be approved by faculty
    source_metrics     jsonb,                                     -- metrics the draft was grounded on
    ai_metadata        jsonb,                                     -- model / prompt metadata when ai_generated
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz,
    CONSTRAINT ck_action_plans_status CHECK (status IN ('DRAFT','SUBMITTED','REVISION_REQUESTED','APPROVED','CLOSED')),
    CONSTRAINT ck_action_plans_review CHECK (status NOT IN ('APPROVED','REVISION_REQUESTED') OR (reviewer_user_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT ck_action_plans_ai     CHECK (ai_generated = false OR ai_metadata IS NOT NULL),
    CONSTRAINT ck_action_plans_self   CHECK (previous_plan_id IS NULL OR previous_plan_id <> id)
);
CREATE INDEX ix_action_plans_course ON action_plans (course_id, academic_year_id, semester_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_action_plans_dept   ON action_plans (department_id, academic_year_id, status) WHERE deleted_at IS NULL;
SELECT register_table('action_plans');

CREATE TABLE action_plan_actions (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    action_plan_id     uuid NOT NULL REFERENCES action_plans (id),
    sequence_no        smallint NOT NULL,
    action_text        text NOT NULL,                  -- action proposed to bridge the gap
    owner_user_id      uuid REFERENCES users (id),
    due_date           date,
    status             text NOT NULL DEFAULT 'PENDING',
    action_taken       text,                           -- "Outcomes on actions" section of the workbook
    change_observed    text,
    completed_at       timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    deleted_at         timestamptz,
    CONSTRAINT ck_apa_status    CHECK (status IN ('PENDING','IN_PROGRESS','COMPLETED','CANCELLED')),
    CONSTRAINT ck_apa_completed CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_apa_seq ON action_plan_actions (action_plan_id, sequence_no) WHERE deleted_at IS NULL;
CREATE INDEX ix_apa_owner ON action_plan_actions (owner_user_id, status) WHERE deleted_at IS NULL;
SELECT register_table('action_plan_actions');

-- report_snapshots: a frozen copy of everything a report showed, plus the mappings and policy used
CREATE TABLE report_snapshots (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id     uuid NOT NULL REFERENCES institutions (id),
    department_id      uuid REFERENCES departments (id),
    course_id          uuid REFERENCES courses (id),
    academic_year_id   uuid NOT NULL REFERENCES academic_years (id),
    semester_id        uuid REFERENCES semesters (id),
    policy_version_id  uuid REFERENCES calculation_policy_versions (id),
    calculation_run_id uuid,
    report_type        text NOT NULL,
    version_no         integer NOT NULL DEFAULT 1,
    status             text NOT NULL DEFAULT 'GENERATED',
    report_data        jsonb NOT NULL,                  -- the values printed on the report
    mappings_used      jsonb NOT NULL DEFAULT '{}'::jsonb,   -- question-CO and CO-PO mapping rows (with version numbers) used
    policy_used        jsonb,                           -- copy of the policy values at generation time
    file_name          text,
    storage_key        text,
    file_hash          text,
    generated_by       uuid REFERENCES users (id),
    generated_at       timestamptz NOT NULL DEFAULT now(),
    archived_at        timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    CONSTRAINT ck_report_snapshots_type    CHECK (report_type IN
        ('INDIVIDUAL_STUDENT','ASSESSMENT_MARK_SHEET','CIE_SUMMARY','CO_ATTAINMENT_MATRIX','CO_ATTAINMENT_SUMMARY',
         'PO_PSO_ATTAINMENT','SURVEY_SUMMARY','ACTION_PLAN','COURSE_OVERVIEW','OTHER')),
    CONSTRAINT ck_report_snapshots_status  CHECK (status IN ('GENERATED','REVIEWED','APPROVED','ARCHIVED')),
    CONSTRAINT ck_report_snapshots_version CHECK (version_no >= 1)
);
CREATE UNIQUE INDEX uq_report_snapshots_version ON report_snapshots
    (institution_id, report_type, course_id, academic_year_id, semester_id, version_no) NULLS NOT DISTINCT;
CREATE INDEX ix_report_snapshots_course ON report_snapshots (course_id, report_type, generated_at DESC);
SELECT register_table('report_snapshots');
-- the data columns of a snapshot can never change; only workflow status / archive flag
SELECT make_append_only('report_snapshots', 'status', 'archived_at');
SELECT attach_row_audit('report_snapshots');

-- ===== V9__indexes_and_views.sql =====
-- V9: performance indexes and the template-total view (both members)
-- Unique and foreign-key lookups already have indexes from V2-V8; this adds the access paths the
-- application needs: marks grid, per-student reports, calculation reads and pagination.

-- Full marks grid for one course: assessments of the course -> all marks, index-only where possible.
CREATE INDEX ix_assessments_course ON assessments (course_id, academic_year_id, semester_id, section_id)
    WHERE deleted_at IS NULL;
CREATE INDEX ix_student_marks_grid ON student_marks (assessment_id, student_id, question_id)
    INCLUDE (obtained_marks, mark_status, max_marks) WHERE deleted_at IS NULL;
CREATE INDEX ix_student_marks_question ON student_marks (question_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_student_marks_import   ON student_marks (import_job_id) WHERE import_job_id IS NOT NULL;
CREATE INDEX ix_student_marks_updated  ON student_marks (updated_at DESC);

-- Student lookup / pagination by name and USN
CREATE INDEX ix_students_name ON students (institution_id, lower(full_name), id) WHERE deleted_at IS NULL;
CREATE INDEX ix_enrollments_student ON enrollments (student_id) WHERE deleted_at IS NULL;

-- Attendance and assessments by course
CREATE INDEX ix_attendance_course ON attendance (course_id, academic_year_id, semester_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_assessments_parent ON assessments (parent_assessment_id) WHERE parent_assessment_id IS NOT NULL;
CREATE INDEX ix_assessments_config ON assessments (config_id) WHERE config_id IS NOT NULL;

-- Foreign keys without a supporting index yet
CREATE INDEX ix_course_outcomes_course ON course_outcomes (course_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_courses_department ON courses (department_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_sections_semester ON sections (semester_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_survey_questions_co ON survey_questions (course_outcome_id) WHERE course_outcome_id IS NOT NULL;
CREATE INDEX ix_action_plan_actions_plan ON action_plan_actions (action_plan_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_qcm_question ON question_co_mapping (question_id, superseded_at);
CREATE INDEX ix_policy_institution ON calculation_policy_versions (institution_id, status, effective_from DESC) WHERE deleted_at IS NULL;

-- Totals per student and assessment, computed from the relational choice-group configuration.
-- Shows that CIE-I/II/III (best-of groups) need no schema change or hard-coded formula.
-- Only ENTERED marks add up; absent/withheld/exempt/missing contribute nothing here.
-- Groups with selection_rule = CUSTOM are reported separately (has_custom_group) for the calculation engine.
CREATE OR REPLACE VIEW v_assessment_student_totals AS
WITH sa AS (
    SELECT DISTINCT student_id, assessment_id FROM student_marks WHERE deleted_at IS NULL
), opt AS (
    SELECT sa.student_id, sa.assessment_id, q.choice_group_id, COALESCE(q.option_key, q.question_label) AS option_key,
           SUM(COALESCE(m.obtained_marks, 0)) AS option_sum
      FROM sa
      JOIN assessment_questions q ON q.assessment_id = sa.assessment_id AND q.deleted_at IS NULL
      LEFT JOIN student_marks m ON m.student_id = sa.student_id AND m.question_id = q.id AND m.deleted_at IS NULL
     GROUP BY sa.student_id, sa.assessment_id, q.choice_group_id, COALESCE(q.option_key, q.question_label)
), ranked AS (
    SELECT o.*, g.selection_rule, g.pick_count,
           ROW_NUMBER() OVER (PARTITION BY o.student_id, o.assessment_id, o.choice_group_id
                              ORDER BY o.option_sum DESC, o.option_key) AS rn
      FROM opt o
      LEFT JOIN question_choice_groups g ON g.id = o.choice_group_id AND g.deleted_at IS NULL
)
SELECT r.student_id, r.assessment_id,
       SUM(r.option_sum) FILTER (WHERE r.choice_group_id IS NULL
                                    OR r.selection_rule IN ('MANDATORY','ALL')
                                    OR (r.selection_rule = 'BEST_OF' AND r.rn <= r.pick_count)) AS total_marks,
       bool_or(r.selection_rule = 'CUSTOM') AS has_custom_group
  FROM ranked r
 GROUP BY r.student_id, r.assessment_id;

-- ===== V10__seed_reference.sql =====
-- V10: seed data that every environment needs: roles, default assessment templates (CIE-I/II/III,
-- assignment, SEE), default course-end survey with rating labels, and a bootstrap function that
-- gives a new institution its starting configuration. No student data.

INSERT INTO roles (name, description) VALUES
    ('SYSTEM_ADMIN',  'Manages institution, departments, academic years, users, role grants, global settings, templates and backups'),
    ('HOD_REVIEWER',  'Views department and course dashboards; reviews and approves reports and action plans'),
    ('COURSE_FACULTY','Manages assigned courses: assessments, marks, CO mapping, calculations, reports and action plans'),
    ('STUDENT',       'Views own published marks and reports; submits surveys');

-- ------------------------------------------------------------------ default assessment templates
-- Question marks are ILLUSTRATIVE (the blueprint gives the totals 50 / 25 / 25 and the grouping, not the
-- per-question marks). Replace them with the workbook values; the grouping rules are the real ones.
INSERT INTO assessment_config (institution_id, config_name, assessment_type, assessment_category, version_no, max_marks, structure, effective_from) VALUES
(NULL, 'CIE-I standard', 'CIE_I', 'FORMATIVE', 1, 50, $j$
 {"illustrative_marks": true,
  "note": "Questions 1a-4c in four three-part options; per group the higher option sum counts; the two group winners are added.",
  "groups": [
   {"group_no":1,"name":"Group 1","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q1","questions":[{"label":"1a","max":8},{"label":"1b","max":8},{"label":"1c","max":9}]},
     {"key":"Q2","questions":[{"label":"2a","max":8},{"label":"2b","max":8},{"label":"2c","max":9}]}]},
   {"group_no":2,"name":"Group 2","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q3","questions":[{"label":"3a","max":8},{"label":"3b","max":8},{"label":"3c","max":9}]},
     {"key":"Q4","questions":[{"label":"4a","max":8},{"label":"4b","max":8},{"label":"4c","max":9}]}]}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'CIE-II standard', 'CIE_II', 'FORMATIVE', 1, 25, $j$
 {"illustrative_marks": true,
  "note": "Group 1: columns D:E vs G:H. Group 2: J:K vs M:O. Total is the sum of the two group maxima.",
  "groups": [
   {"group_no":1,"name":"Group 1","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q1","questions":[{"label":"1a","max":6},{"label":"1b","max":6.5}]},
     {"key":"Q2","questions":[{"label":"2a","max":6},{"label":"2b","max":6.5}]}]},
   {"group_no":2,"name":"Group 2","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q3","questions":[{"label":"3a","max":6},{"label":"3b","max":6.5}]},
     {"key":"Q4","questions":[{"label":"4a","max":4},{"label":"4b","max":4},{"label":"4c","max":4.5}]}]}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'CIE-III standard', 'CIE_III', 'FORMATIVE', 1, 25, $j$
 {"illustrative_marks": true,
  "note": "Questions 1a-4b. Group 1: D:E vs F:G. Group 2: H:I vs J:K. Total is the sum of the two group maxima.",
  "groups": [
   {"group_no":1,"name":"Group 1","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q1","questions":[{"label":"1a","max":6},{"label":"1b","max":6.5}]},
     {"key":"Q2","questions":[{"label":"2a","max":6},{"label":"2b","max":6.5}]}]},
   {"group_no":2,"name":"Group 2","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q3","questions":[{"label":"3a","max":6},{"label":"3b","max":6.5}]},
     {"key":"Q4","questions":[{"label":"4a","max":6},{"label":"4b","max":6.5}]}]}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'Assignment standard', 'ASSIGNMENT', 'FORMATIVE', 1, 10, $j$
 {"note": "One assignment component (A1..A5 are separate assessments under a parent). Single mapped question.",
  "groups": [], "ungrouped": [{"label":"A","max":10}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'SEE summative standard', 'SEE', 'SUMMATIVE', 1, 50, $j$
 {"note": "Summative source per the workbook: CIE-I SEE score, max 50. Source and max are configurable (open item).",
  "groups": [], "ungrouped": [{"label":"SEE","max":50}]}
 $j$::jsonb, DATE '2000-01-01');

-- ------------------------------------------------------------------ default survey
WITH t AS (
    INSERT INTO survey_templates (institution_id, name, description, status, anonymity_mode, rating_scale, is_default)
    VALUES (NULL, 'Course End Survey (default)',
            'Six rating questions on a 0-4 scale. Question 6 counts only ratings 2-4, which reproduces the workbook; confirm this rule with the academic owner.',
            'PUBLISHED', 'NAMED',
            '[{"value":0,"label":"Zero (No Ability)"},
              {"value":1,"label":"One (Some Ability)"},
              {"value":2,"label":"Two (Adequate Ability)"},
              {"value":3,"label":"Three (More than Adequate Ability)"},
              {"value":4,"label":"Four (High Ability)"}]'::jsonb,
            true)
    RETURNING id)
INSERT INTO survey_questions (template_id, sequence_no, question_text, question_type, counted_rating_values)
SELECT t.id, n, 'Rate your ability to achieve course outcome CO' || n, 'RATING',
       CASE WHEN n = 6 THEN ARRAY[2,3,4]::smallint[] ELSE NULL END
  FROM t, generate_series(1, 6) AS n;

-- ------------------------------------------------------------------ bootstrap for a new institution
CREATE OR REPLACE FUNCTION seed_institution_defaults(p_institution uuid) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    v_tpl uuid;
    v_new uuid;
BEGIN
    -- calculation policy v1 (DRAFT, workbook values). Must be approved by an authorised user before use.
    INSERT INTO calculation_policy_versions (institution_id, version_no, version_name, effective_from, notes)
    SELECT p_institution, 1, 'Initial policy (workbook defaults)', current_date,
           'Workbook values: formative/summative 50/50, direct/indirect 90/10, target 60, thresholds 50/60/70, ROUNDUP 2 decimals.'
     WHERE NOT EXISTS (SELECT 1 FROM calculation_policy_versions WHERE institution_id = p_institution);

    -- institution copy of the default assessment templates
    INSERT INTO assessment_config (institution_id, config_name, assessment_type, assessment_category, version_no, max_marks, weightage, structure, effective_from)
    SELECT p_institution, c.config_name, c.assessment_type, c.assessment_category, 1, c.max_marks, c.weightage, c.structure, current_date
      FROM assessment_config c
     WHERE c.institution_id IS NULL AND c.deleted_at IS NULL
       AND NOT EXISTS (SELECT 1 FROM assessment_config x WHERE x.institution_id = p_institution AND x.config_name = c.config_name);

    -- institution copy of the default survey
    FOR v_tpl IN SELECT id FROM survey_templates WHERE is_default AND institution_id IS NULL AND deleted_at IS NULL LOOP
        IF NOT EXISTS (SELECT 1 FROM survey_templates WHERE institution_id = p_institution AND parent_template_id = v_tpl) THEN
            INSERT INTO survey_templates (institution_id, parent_template_id, name, description, status, anonymity_mode, rating_scale, is_default)
            SELECT p_institution, id, name, description, 'DRAFT', anonymity_mode, rating_scale, true
              FROM survey_templates WHERE id = v_tpl
            RETURNING id INTO v_new;
            INSERT INTO survey_questions (template_id, sequence_no, question_text, question_type, options, is_required, counted_rating_values, include_in_attainment)
            SELECT v_new, sequence_no, question_text, question_type, options, is_required, counted_rating_values, include_in_attainment
              FROM survey_questions WHERE template_id = v_tpl AND deleted_at IS NULL;
        END IF;
    END LOOP;

    -- the twelve POs named in the blueprint (statements are filled in by the institution)
    INSERT INTO program_outcomes (institution_id, po_code, title)
    SELECT p_institution, 'PO' || n, t
      FROM unnest(ARRAY['Apply Knowledge','Solve Problems','Design/Development of Solution','Conduct Investigations','Use Modern Tools',
                        'Engineer and Society','Environment and Sustainability','Professional Ethics','Individual and Team Work',
                        'Communicate Effectively','Project Management and Finance','Life-long Learning'])
           WITH ORDINALITY AS x(t, n)
     WHERE NOT EXISTS (SELECT 1 FROM program_outcomes WHERE institution_id = p_institution AND po_code = 'PO' || x.n);
END $$;

-- Builds an assessment (groups + questions) from a configuration version. CIE-I/II/III are produced
-- by this function from data, not by code that knows about CIE-I/II/III.
CREATE OR REPLACE FUNCTION build_assessment_from_config(
    p_config uuid, p_course uuid, p_year uuid, p_semester uuid, p_name text, p_date date DEFAULT NULL, p_section uuid DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql AS $$
DECLARE
    c        assessment_config%ROWTYPE;
    v_id     uuid;
    v_group  uuid;
    g        jsonb;
    o        jsonb;
    q        jsonb;
    v_seq    smallint := 0;
BEGIN
    SELECT * INTO c FROM assessment_config WHERE id = p_config;
    IF NOT FOUND THEN RAISE EXCEPTION 'assessment_config % not found', p_config; END IF;

    INSERT INTO assessments (course_id, academic_year_id, semester_id, section_id, config_id, assessment_type, assessment_category,
                             assessment_name, assessment_date, max_marks, weightage)
    VALUES (p_course, p_year, p_semester, p_section, c.id, c.assessment_type, c.assessment_category,
            p_name, p_date, c.max_marks, c.weightage)
    RETURNING id INTO v_id;

    FOR g IN SELECT * FROM jsonb_array_elements(COALESCE(c.structure->'groups', '[]'::jsonb)) LOOP
        INSERT INTO question_choice_groups (assessment_id, group_no, group_name, selection_rule, pick_count, rule_definition)
        VALUES (v_id, (g->>'group_no')::smallint, g->>'name', COALESCE(g->>'rule', 'ALL'),
                NULLIF(g->>'pick', '')::smallint, COALESCE(g->'rule_definition', '{}'::jsonb))
        RETURNING id INTO v_group;
        FOR o IN SELECT * FROM jsonb_array_elements(g->'options') LOOP
            FOR q IN SELECT * FROM jsonb_array_elements(o->'questions') LOOP
                v_seq := v_seq + 1;
                INSERT INTO assessment_questions (assessment_id, choice_group_id, option_key, sequence_no, question_label,
                                                  main_question_no, sub_label, max_marks)
                VALUES (v_id, v_group, o->>'key', v_seq, q->>'label',
                        NULLIF(regexp_replace(q->>'label', '\D', '', 'g'), '')::smallint,
                        NULLIF(regexp_replace(q->>'label', '\d', '', 'g'), ''),
                        (q->>'max')::numeric);
            END LOOP;
        END LOOP;
    END LOOP;

    FOR q IN SELECT * FROM jsonb_array_elements(COALESCE(c.structure->'ungrouped', '[]'::jsonb)) LOOP
        v_seq := v_seq + 1;
        INSERT INTO assessment_questions (assessment_id, sequence_no, question_label, max_marks)
        VALUES (v_id, v_seq, q->>'label', (q->>'max')::numeric);
    END LOOP;
    RETURN v_id;
END $$;

-- ===== V11__comments.sql =====
-- V11: table and column comments (generated by tools/generate_docs.py; do not edit by hand).
-- The same text appears in docs/ERD.md. psql: \d+ table  shows these descriptions.

COMMENT ON TABLE academic_years IS 'An academic year such as 2025-26 with its dates and status.';
COMMENT ON COLUMN academic_years.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN academic_years.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN academic_years.year_name IS 'Label such as 2025-26.';
COMMENT ON COLUMN academic_years.start_date IS 'First day of the year.';
COMMENT ON COLUMN academic_years.end_date IS 'Last day of the year.';
COMMENT ON COLUMN academic_years.status IS 'UPCOMING, ACTIVE or COMPLETED.';
COMMENT ON COLUMN academic_years.created_at IS 'When the row was created.';
COMMENT ON COLUMN academic_years.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN academic_years.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN academic_years.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE action_plan_actions IS 'One action of a plan with owner, due date, action taken and change observed.';
COMMENT ON COLUMN action_plan_actions.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN action_plan_actions.action_plan_id IS 'Reference to action_plans.';
COMMENT ON COLUMN action_plan_actions.sequence_no IS 'Order in the plan.';
COMMENT ON COLUMN action_plan_actions.action_text IS 'Action proposed to bridge the gap.';
COMMENT ON COLUMN action_plan_actions.owner_user_id IS 'Reference to users.';
COMMENT ON COLUMN action_plan_actions.due_date IS 'Deadline.';
COMMENT ON COLUMN action_plan_actions.status IS 'PENDING, IN_PROGRESS, COMPLETED or CANCELLED.';
COMMENT ON COLUMN action_plan_actions.action_taken IS 'What was done.';
COMMENT ON COLUMN action_plan_actions.change_observed IS 'Change seen after the action.';
COMMENT ON COLUMN action_plan_actions.completed_at IS 'When it was completed.';
COMMENT ON COLUMN action_plan_actions.created_at IS 'When the row was created.';
COMMENT ON COLUMN action_plan_actions.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN action_plan_actions.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN action_plan_actions.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE action_plans IS 'A plan to close a gap between target and attainment, with review workflow; AI drafts are flagged.';
COMMENT ON COLUMN action_plans.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN action_plans.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN action_plans.department_id IS 'Reference to departments.';
COMMENT ON COLUMN action_plans.course_id IS 'Reference to courses.';
COMMENT ON COLUMN action_plans.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN action_plans.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN action_plans.course_outcome_id IS 'Reference to course_outcomes.';
COMMENT ON COLUMN action_plans.program_outcome_id IS 'Reference to program_outcomes.';
COMMENT ON COLUMN action_plans.previous_plan_id IS 'Reference to action_plans.';
COMMENT ON COLUMN action_plans.calculation_run_id IS 'Result run the gap came from.';
COMMENT ON COLUMN action_plans.title IS 'Short title.';
COMMENT ON COLUMN action_plans.target_value IS 'Target.';
COMMENT ON COLUMN action_plans.attained_value IS 'Attained value.';
COMMENT ON COLUMN action_plans.gap_value IS 'Derived: target minus attained.';
COMMENT ON COLUMN action_plans.observation IS 'Observation text.';
COMMENT ON COLUMN action_plans.status IS 'DRAFT, SUBMITTED, REVISION_REQUESTED, APPROVED or CLOSED.';
COMMENT ON COLUMN action_plans.author_user_id IS 'Reference to users.';
COMMENT ON COLUMN action_plans.reviewer_user_id IS 'Reference to users.';
COMMENT ON COLUMN action_plans.reviewed_at IS 'When the reviewer decided.';
COMMENT ON COLUMN action_plans.review_comments IS 'Reviewer comments.';
COMMENT ON COLUMN action_plans.ai_generated IS 'True when drafted by AI; always editable and never final.';
COMMENT ON COLUMN action_plans.source_metrics IS 'Metrics the draft was grounded on (JSON).';
COMMENT ON COLUMN action_plans.ai_metadata IS 'Model and prompt details for traceability (JSON).';
COMMENT ON COLUMN action_plans.created_at IS 'When the row was created.';
COMMENT ON COLUMN action_plans.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN action_plans.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN action_plans.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE assessment_config IS 'A versioned assessment template (for example CIE-I): total marks, weight and the group/question blueprint.';
COMMENT ON COLUMN assessment_config.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN assessment_config.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN assessment_config.course_id IS 'Reference to courses.';
COMMENT ON COLUMN assessment_config.config_name IS 'Template name such as CIE-I standard.';
COMMENT ON COLUMN assessment_config.assessment_type IS 'CIE_I, CIE_II, CIE_III, ASSIGNMENT, SEE or a configured type.';
COMMENT ON COLUMN assessment_config.assessment_category IS 'FORMATIVE or SUMMATIVE.';
COMMENT ON COLUMN assessment_config.version_no IS 'Version of this template; a change adds a new version.';
COMMENT ON COLUMN assessment_config.max_marks IS 'Total marks the assessment is counted out of (for example 50 or 25).';
COMMENT ON COLUMN assessment_config.weightage IS 'Optional weight percentage.';
COMMENT ON COLUMN assessment_config.structure IS 'JSON blueprint of groups, options and questions used to build an assessment.';
COMMENT ON COLUMN assessment_config.effective_from IS 'First date this version applies.';
COMMENT ON COLUMN assessment_config.superseded_at IS 'When a newer version replaced this one.';
COMMENT ON COLUMN assessment_config.created_at IS 'When the row was created.';
COMMENT ON COLUMN assessment_config.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN assessment_config.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN assessment_config.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE assessment_questions IS 'A question or sub-question with its label, maximum marks and the choice-group option it belongs to.';
COMMENT ON COLUMN assessment_questions.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN assessment_questions.assessment_id IS 'Reference to assessments.';
COMMENT ON COLUMN assessment_questions.choice_group_id IS 'Reference to the related row.';
COMMENT ON COLUMN assessment_questions.option_key IS 'Bundle of questions inside the group, for example Q1 or Q2; the best bundle counts for BEST_OF.';
COMMENT ON COLUMN assessment_questions.sequence_no IS 'Column order in the marks grid.';
COMMENT ON COLUMN assessment_questions.question_label IS 'Label such as 1a.';
COMMENT ON COLUMN assessment_questions.main_question_no IS 'Number part of the label.';
COMMENT ON COLUMN assessment_questions.sub_label IS 'Letter part of the label.';
COMMENT ON COLUMN assessment_questions.question_text IS 'Question wording.';
COMMENT ON COLUMN assessment_questions.max_marks IS 'Maximum marks, exact decimal.';
COMMENT ON COLUMN assessment_questions.created_at IS 'When the row was created.';
COMMENT ON COLUMN assessment_questions.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN assessment_questions.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN assessment_questions.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE assessments IS 'One assessment of a course (a CIE, an assignment, an exam) built from a configuration version.';
COMMENT ON COLUMN assessments.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN assessments.course_id IS 'Reference to courses.';
COMMENT ON COLUMN assessments.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN assessments.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN assessments.section_id IS 'Reference to sections.';
COMMENT ON COLUMN assessments.config_id IS 'Reference to assessment_config.';
COMMENT ON COLUMN assessments.parent_assessment_id IS 'Reference to assessments.';
COMMENT ON COLUMN assessments.assessment_type IS 'CIE_I, CIE_II, CIE_III, ASSIGNMENT, SEE or a configured type.';
COMMENT ON COLUMN assessments.assessment_category IS 'FORMATIVE or SUMMATIVE.';
COMMENT ON COLUMN assessments.assessment_name IS 'Name shown to users.';
COMMENT ON COLUMN assessments.component_label IS 'Label of a component, for example A1 to A5 for assignments.';
COMMENT ON COLUMN assessments.assessment_date IS 'Date held.';
COMMENT ON COLUMN assessments.status IS 'DRAFT, PUBLISHED, LOCKED or ARCHIVED.';
COMMENT ON COLUMN assessments.max_marks IS 'Marks the assessment is counted out of.';
COMMENT ON COLUMN assessments.weightage IS 'Optional weight percentage.';
COMMENT ON COLUMN assessments.choice_rule IS 'Extra rule details in JSON that the group table cannot express.';
COMMENT ON COLUMN assessments.locked_at IS 'When marks entry was locked.';
COMMENT ON COLUMN assessments.published_at IS 'When results were published.';
COMMENT ON COLUMN assessments.created_at IS 'When the row was created.';
COMMENT ON COLUMN assessments.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN assessments.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN assessments.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE attendance IS 'Classes attended and conducted per student and course; the percentage is derived.';
COMMENT ON COLUMN attendance.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN attendance.student_id IS 'Reference to students.';
COMMENT ON COLUMN attendance.course_id IS 'Reference to courses.';
COMMENT ON COLUMN attendance.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN attendance.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN attendance.assessment_id IS 'Reference to assessments.';
COMMENT ON COLUMN attendance.attended_classes IS 'Classes the student attended.';
COMMENT ON COLUMN attendance.conducted_classes IS 'Classes conducted; attended can never exceed it.';
COMMENT ON COLUMN attendance.attendance_percent IS 'Derived: attended / conducted * 100, NULL when nothing was conducted.';
COMMENT ON COLUMN attendance.entry_source IS 'MANUAL, IMPORT, PASTE or SYSTEM.';
COMMENT ON COLUMN attendance.import_job_id IS 'Reference to import_jobs.';
COMMENT ON COLUMN attendance.created_at IS 'When the row was created.';
COMMENT ON COLUMN attendance.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN attendance.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN attendance.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE audit_logs IS 'Append-only trail of who changed what and when, with before/after values and the reason.';
COMMENT ON COLUMN audit_logs.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN audit_logs.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN audit_logs.user_id IS 'Reference to users.';
COMMENT ON COLUMN audit_logs.occurred_at IS 'When the change happened.';
COMMENT ON COLUMN audit_logs.entity_name IS 'Table or business entity that changed.';
COMMENT ON COLUMN audit_logs.entity_id IS 'Id of the changed row (not a foreign key: it can point at any table).';
COMMENT ON COLUMN audit_logs.action_type IS 'INSERT, UPDATE, SOFT_DELETE, LOGIN, PUBLISH, LOCK, APPROVE and similar.';
COMMENT ON COLUMN audit_logs.before_values IS 'Row before the change (JSON).';
COMMENT ON COLUMN audit_logs.after_values IS 'Row after the change (JSON).';
COMMENT ON COLUMN audit_logs.reason IS 'Why the change was made; required by the application for locked or published data.';
COMMENT ON COLUMN audit_logs.ip_address IS 'Client address.';
COMMENT ON COLUMN audit_logs.user_agent IS 'Client software.';
COMMENT ON COLUMN audit_logs.request_id IS 'Application request id for tracing.';
COMMENT ON COLUMN audit_logs.created_at IS 'When the row was created.';
COMMENT ON COLUMN audit_logs.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN audit_logs.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE calculation_policy_versions IS 'A versioned set of weights, targets, thresholds, rounding and mark-handling rules with effective dates and approval.';
COMMENT ON COLUMN calculation_policy_versions.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN calculation_policy_versions.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN calculation_policy_versions.version_no IS 'Version number, unique per institution.';
COMMENT ON COLUMN calculation_policy_versions.version_name IS 'Human name of the version.';
COMMENT ON COLUMN calculation_policy_versions.status IS 'DRAFT, APPROVED or RETIRED; approved versions are frozen.';
COMMENT ON COLUMN calculation_policy_versions.formative_weight IS 'Formative share in percent (workbook 50).';
COMMENT ON COLUMN calculation_policy_versions.summative_weight IS 'Summative share in percent (workbook 50).';
COMMENT ON COLUMN calculation_policy_versions.direct_weight IS 'Direct share in percent (workbook 90).';
COMMENT ON COLUMN calculation_policy_versions.indirect_weight IS 'Indirect share in percent (workbook 10).';
COMMENT ON COLUMN calculation_policy_versions.target_student_score_pct IS 'Score a student must reach to count as meeting the target (workbook 60).';
COMMENT ON COLUMN calculation_policy_versions.threshold_level_1 IS 'Below this percentage the level is 0 (workbook 50).';
COMMENT ON COLUMN calculation_policy_versions.threshold_level_2 IS 'At or above this percentage the level is 2 (workbook 60).';
COMMENT ON COLUMN calculation_policy_versions.threshold_level_3 IS 'At or above this percentage the level is 3 (workbook 70).';
COMMENT ON COLUMN calculation_policy_versions.rounding_mode IS 'ROUNDUP (Excel ROUNDUP) or another mode.';
COMMENT ON COLUMN calculation_policy_versions.rounding_decimals IS 'Decimal places to round to.';
COMMENT ON COLUMN calculation_policy_versions.missing_mark_rule IS 'How a missing mark counts in the denominator (open item).';
COMMENT ON COLUMN calculation_policy_versions.absent_mark_rule IS 'How an absent mark counts in the denominator (open item).';
COMMENT ON COLUMN calculation_policy_versions.withheld_mark_rule IS 'How a withheld mark counts in the denominator (open item).';
COMMENT ON COLUMN calculation_policy_versions.exempt_mark_rule IS 'How an exempt mark counts in the denominator (open item).';
COMMENT ON COLUMN calculation_policy_versions.summative_source IS 'Where the summative score comes from and its maximum (JSON, open item).';
COMMENT ON COLUMN calculation_policy_versions.po_pso_combine_rule IS 'SEPARATE or COMBINED_WEIGHTED direct and indirect PO values (open item).';
COMMENT ON COLUMN calculation_policy_versions.co_average_blank_rule IS 'Whether blank COs are left out of averages.';
COMMENT ON COLUMN calculation_policy_versions.parameters IS 'Extra policy parameters (JSON).';
COMMENT ON COLUMN calculation_policy_versions.effective_from IS 'First date the version applies.';
COMMENT ON COLUMN calculation_policy_versions.effective_to IS 'Last date; approved versions of one institution never overlap.';
COMMENT ON COLUMN calculation_policy_versions.approved_by IS 'Reference to users.';
COMMENT ON COLUMN calculation_policy_versions.approved_at IS 'When it was approved.';
COMMENT ON COLUMN calculation_policy_versions.notes IS 'Free-text note.';
COMMENT ON COLUMN calculation_policy_versions.created_at IS 'When the row was created.';
COMMENT ON COLUMN calculation_policy_versions.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN calculation_policy_versions.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN calculation_policy_versions.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE co_po_mappings IS 'CO to PO/PSO mapping strength 0-3, with version history.';
COMMENT ON COLUMN co_po_mappings.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN co_po_mappings.course_outcome_id IS 'Reference to course_outcomes.';
COMMENT ON COLUMN co_po_mappings.program_outcome_id IS 'Reference to program_outcomes.';
COMMENT ON COLUMN co_po_mappings.program_specific_outcome_id IS 'PSO the CO maps to; exactly one of PO or PSO is set.';
COMMENT ON COLUMN co_po_mappings.strength IS 'Mapping strength 0 to 3.';
COMMENT ON COLUMN co_po_mappings.version_no IS 'Version of this mapping, starting at 1.';
COMMENT ON COLUMN co_po_mappings.supersedes_id IS 'Row this version replaced.';
COMMENT ON COLUMN co_po_mappings.effective_from IS 'When this version started.';
COMMENT ON COLUMN co_po_mappings.superseded_at IS 'When a newer version replaced it; NULL means current.';
COMMENT ON COLUMN co_po_mappings.change_reason IS 'Why it changed.';
COMMENT ON COLUMN co_po_mappings.created_at IS 'When the row was created.';
COMMENT ON COLUMN co_po_mappings.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN co_po_mappings.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE course_co_attainment IS 'Course-level CO attainment (formative, summative, direct, indirect, final) with the calculation trace; immutable.';
COMMENT ON COLUMN course_co_attainment.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN course_co_attainment.calculation_run_id IS 'Id of the calculation run that wrote the row.';
COMMENT ON COLUMN course_co_attainment.policy_version_id IS 'Reference to calculation_policy_versions.';
COMMENT ON COLUMN course_co_attainment.course_id IS 'Reference to courses.';
COMMENT ON COLUMN course_co_attainment.course_outcome_id IS 'Reference to course_outcomes.';
COMMENT ON COLUMN course_co_attainment.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN course_co_attainment.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN course_co_attainment.section_id IS 'Reference to sections.';
COMMENT ON COLUMN course_co_attainment.students_counted IS 'Students with a valid CO maximum.';
COMMENT ON COLUMN course_co_attainment.students_meeting_target IS 'Students at or above the target score.';
COMMENT ON COLUMN course_co_attainment.formative_percent IS 'Share of students meeting the target.';
COMMENT ON COLUMN course_co_attainment.formative_level IS 'Formative level 0 to 3.';
COMMENT ON COLUMN course_co_attainment.summative_percent IS 'Summative share meeting the target.';
COMMENT ON COLUMN course_co_attainment.summative_level IS 'Summative level 0 to 3.';
COMMENT ON COLUMN course_co_attainment.direct_value IS 'Weighted formative + summative level.';
COMMENT ON COLUMN course_co_attainment.indirect_percent IS 'Survey percentage.';
COMMENT ON COLUMN course_co_attainment.indirect_level IS 'Survey level 0 to 3.';
COMMENT ON COLUMN course_co_attainment.final_value IS 'Weighted direct + indirect, rounded by policy.';
COMMENT ON COLUMN course_co_attainment.calculation_trace IS 'Inputs, intermediate values and the ids of mappings and configurations used (JSON).';
COMMENT ON COLUMN course_co_attainment.calculated_at IS 'When the calculation ran.';
COMMENT ON COLUMN course_co_attainment.created_at IS 'When the row was created.';
COMMENT ON COLUMN course_co_attainment.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN course_co_attainment.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE course_faculty IS 'Assigns a faculty user to a course for a year, semester and optionally a section.';
COMMENT ON COLUMN course_faculty.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN course_faculty.course_id IS 'Reference to courses.';
COMMENT ON COLUMN course_faculty.faculty_user_id IS 'Reference to users.';
COMMENT ON COLUMN course_faculty.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN course_faculty.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN course_faculty.section_id IS 'Reference to sections.';
COMMENT ON COLUMN course_faculty.created_at IS 'When the row was created.';
COMMENT ON COLUMN course_faculty.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN course_faculty.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN course_faculty.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE course_outcomes IS 'The COs of a course; the count and labels are rows, so 5 or 6 (or any number) both work.';
COMMENT ON COLUMN course_outcomes.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN course_outcomes.course_id IS 'Reference to courses.';
COMMENT ON COLUMN course_outcomes.co_number IS 'Order number 1..n, matches the CO identifier row in the Excel IA sheet.';
COMMENT ON COLUMN course_outcomes.co_code IS 'Display label such as CO1.';
COMMENT ON COLUMN course_outcomes.statement IS 'Text of the outcome.';
COMMENT ON COLUMN course_outcomes.target_value IS 'Optional course-level target overriding the policy target.';
COMMENT ON COLUMN course_outcomes.created_at IS 'When the row was created.';
COMMENT ON COLUMN course_outcomes.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN course_outcomes.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN course_outcomes.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE courses IS 'A course (subject) offered by a department.';
COMMENT ON COLUMN courses.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN courses.department_id IS 'Reference to departments.';
COMMENT ON COLUMN courses.course_code IS 'Code unique within the department.';
COMMENT ON COLUMN courses.course_name IS 'Full name.';
COMMENT ON COLUMN courses.credits IS 'Credit value.';
COMMENT ON COLUMN courses.course_type IS 'Theory, lab or similar.';
COMMENT ON COLUMN courses.expected_co_count IS 'Informational count of COs (5 or 6); the real list is course_outcomes.';
COMMENT ON COLUMN courses.created_at IS 'When the row was created.';
COMMENT ON COLUMN courses.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN courses.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN courses.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE departments IS 'A department of an institution (for example CSE); owns courses, sections and PSOs.';
COMMENT ON COLUMN departments.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN departments.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN departments.name IS 'Department name.';
COMMENT ON COLUMN departments.code IS 'Short unique code within the institution, upper case.';
COMMENT ON COLUMN departments.created_at IS 'When the row was created.';
COMMENT ON COLUMN departments.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN departments.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN departments.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE enrollments IS 'A student''s enrolment in a course for a year and semester.';
COMMENT ON COLUMN enrollments.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN enrollments.student_id IS 'Reference to students.';
COMMENT ON COLUMN enrollments.course_id IS 'Reference to courses.';
COMMENT ON COLUMN enrollments.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN enrollments.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN enrollments.section_id IS 'Reference to sections.';
COMMENT ON COLUMN enrollments.enrollment_date IS 'Date of enrolment.';
COMMENT ON COLUMN enrollments.status IS 'ACTIVE, DROPPED or COMPLETED.';
COMMENT ON COLUMN enrollments.created_at IS 'When the row was created.';
COMMENT ON COLUMN enrollments.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN enrollments.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN enrollments.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE import_jobs IS 'One uploaded file and its processing result, with a key that makes retries safe.';
COMMENT ON COLUMN import_jobs.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN import_jobs.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN import_jobs.course_id IS 'Reference to courses.';
COMMENT ON COLUMN import_jobs.assessment_id IS 'Reference to assessments.';
COMMENT ON COLUMN import_jobs.uploaded_by IS 'Reference to users.';
COMMENT ON COLUMN import_jobs.import_type IS 'ROSTER, CIE_MARKS, WORKBOOK, CO_MAPPING and similar.';
COMMENT ON COLUMN import_jobs.file_name IS 'Original file name.';
COMMENT ON COLUMN import_jobs.file_type IS 'File type such as xlsx.';
COMMENT ON COLUMN import_jobs.file_size_bytes IS 'Size of the uploaded file.';
COMMENT ON COLUMN import_jobs.file_hash IS 'SHA-256 of the file.';
COMMENT ON COLUMN import_jobs.storage_key IS 'Where the source file is stored.';
COMMENT ON COLUMN import_jobs.sheet_name IS 'Worksheet imported.';
COMMENT ON COLUMN import_jobs.idempotency_key IS 'Client key; the same key can be submitted again safely.';
COMMENT ON COLUMN import_jobs.status IS 'PENDING, VALIDATING, PREVIEW, CONFIRMED, PROCESSING, COMPLETED, FAILED or CANCELLED.';
COMMENT ON COLUMN import_jobs.total_rows IS 'Rows read.';
COMMENT ON COLUMN import_jobs.successful_rows IS 'Rows stored.';
COMMENT ON COLUMN import_jobs.warning_rows IS 'Rows stored with a warning.';
COMMENT ON COLUMN import_jobs.failed_rows IS 'Rows rejected.';
COMMENT ON COLUMN import_jobs.error_summary IS 'Error counts and examples (JSON).';
COMMENT ON COLUMN import_jobs.source_metadata IS 'Source workbook details (JSON).';
COMMENT ON COLUMN import_jobs.started_at IS 'Processing start.';
COMMENT ON COLUMN import_jobs.completed_at IS 'Processing end.';
COMMENT ON COLUMN import_jobs.created_at IS 'When the row was created.';
COMMENT ON COLUMN import_jobs.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN import_jobs.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE institutions IS 'A college or university; the top-level tenant that owns departments, users and policy.';
COMMENT ON COLUMN institutions.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN institutions.name IS 'Official name.';
COMMENT ON COLUMN institutions.code IS 'Short unique code, upper case.';
COMMENT ON COLUMN institutions.address IS 'Postal address.';
COMMENT ON COLUMN institutions.created_at IS 'When the row was created.';
COMMENT ON COLUMN institutions.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN institutions.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN institutions.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE po_pso_results IS 'PO/PSO attainment (weighted sum, maximum weight, percentage, grade) for one run; immutable.';
COMMENT ON COLUMN po_pso_results.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN po_pso_results.calculation_run_id IS 'Id of the calculation run that wrote the row.';
COMMENT ON COLUMN po_pso_results.policy_version_id IS 'Reference to calculation_policy_versions.';
COMMENT ON COLUMN po_pso_results.course_id IS 'Reference to courses.';
COMMENT ON COLUMN po_pso_results.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN po_pso_results.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN po_pso_results.program_outcome_id IS 'Reference to program_outcomes.';
COMMENT ON COLUMN po_pso_results.program_specific_outcome_id IS 'Reference to program_specific_outcomes.';
COMMENT ON COLUMN po_pso_results.basis IS 'DIRECT, INDIRECT or COMBINED.';
COMMENT ON COLUMN po_pso_results.weighted_sum IS 'Sum of CO contributions.';
COMMENT ON COLUMN po_pso_results.max_weight IS 'Sum of mapping strengths.';
COMMENT ON COLUMN po_pso_results.percentage IS 'Weighted sum / maximum weight * 100.';
COMMENT ON COLUMN po_pso_results.grade IS 'Grade after rounding.';
COMMENT ON COLUMN po_pso_results.calculation_trace IS 'CO values and mapping row ids used (JSON).';
COMMENT ON COLUMN po_pso_results.calculated_at IS 'When the calculation ran.';
COMMENT ON COLUMN po_pso_results.created_at IS 'When the row was created.';
COMMENT ON COLUMN po_pso_results.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN po_pso_results.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE program_outcomes IS 'Programme outcomes PO1-PO12 of an institution.';
COMMENT ON COLUMN program_outcomes.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN program_outcomes.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN program_outcomes.po_code IS 'PO1 to PO12.';
COMMENT ON COLUMN program_outcomes.title IS 'Short title such as Apply Knowledge.';
COMMENT ON COLUMN program_outcomes.statement IS 'Full statement.';
COMMENT ON COLUMN program_outcomes.created_at IS 'When the row was created.';
COMMENT ON COLUMN program_outcomes.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN program_outcomes.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN program_outcomes.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE program_specific_outcomes IS 'Programme-specific outcomes (PSO1-PSO3) of a department.';
COMMENT ON COLUMN program_specific_outcomes.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN program_specific_outcomes.department_id IS 'Reference to departments.';
COMMENT ON COLUMN program_specific_outcomes.pso_code IS 'PSO1 to PSO3.';
COMMENT ON COLUMN program_specific_outcomes.title IS 'Short title.';
COMMENT ON COLUMN program_specific_outcomes.statement IS 'Full statement.';
COMMENT ON COLUMN program_specific_outcomes.created_at IS 'When the row was created.';
COMMENT ON COLUMN program_specific_outcomes.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN program_specific_outcomes.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN program_specific_outcomes.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE question_choice_groups IS 'A selection rule inside an assessment: best-of, mandatory, all or custom.';
COMMENT ON COLUMN question_choice_groups.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN question_choice_groups.assessment_id IS 'Reference to assessments.';
COMMENT ON COLUMN question_choice_groups.group_no IS 'Order of the group in the assessment.';
COMMENT ON COLUMN question_choice_groups.group_name IS 'Group name.';
COMMENT ON COLUMN question_choice_groups.selection_rule IS 'BEST_OF, MANDATORY, ALL or CUSTOM.';
COMMENT ON COLUMN question_choice_groups.pick_count IS 'For BEST_OF, how many options count.';
COMMENT ON COLUMN question_choice_groups.rule_definition IS 'Parameters of a CUSTOM rule (JSON).';
COMMENT ON COLUMN question_choice_groups.instructions IS 'Instructions printed for students.';
COMMENT ON COLUMN question_choice_groups.created_at IS 'When the row was created.';
COMMENT ON COLUMN question_choice_groups.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN question_choice_groups.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN question_choice_groups.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE question_co_mapping IS 'Which CO a question measures, with version history (a change adds a row, never edits one).';
COMMENT ON COLUMN question_co_mapping.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN question_co_mapping.question_id IS 'Reference to assessment_questions.';
COMMENT ON COLUMN question_co_mapping.course_outcome_id IS 'Reference to course_outcomes.';
COMMENT ON COLUMN question_co_mapping.mapping_weight IS 'Share of the question that counts for the CO.';
COMMENT ON COLUMN question_co_mapping.version_no IS 'Version of this mapping, starting at 1.';
COMMENT ON COLUMN question_co_mapping.supersedes_id IS 'Row this version replaced.';
COMMENT ON COLUMN question_co_mapping.effective_from IS 'When this version started.';
COMMENT ON COLUMN question_co_mapping.superseded_at IS 'When a newer version replaced it; NULL means current.';
COMMENT ON COLUMN question_co_mapping.change_reason IS 'Why it changed.';
COMMENT ON COLUMN question_co_mapping.created_at IS 'When the row was created.';
COMMENT ON COLUMN question_co_mapping.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN question_co_mapping.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE report_snapshots IS 'A frozen copy of a generated report with the mappings and policy used; values never change.';
COMMENT ON COLUMN report_snapshots.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN report_snapshots.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN report_snapshots.department_id IS 'Reference to departments.';
COMMENT ON COLUMN report_snapshots.course_id IS 'Reference to courses.';
COMMENT ON COLUMN report_snapshots.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN report_snapshots.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN report_snapshots.policy_version_id IS 'Reference to calculation_policy_versions.';
COMMENT ON COLUMN report_snapshots.calculation_run_id IS 'Result run used.';
COMMENT ON COLUMN report_snapshots.report_type IS 'Kind of report, for example CO_ATTAINMENT_SUMMARY.';
COMMENT ON COLUMN report_snapshots.version_no IS 'Version number of this report for the course and period.';
COMMENT ON COLUMN report_snapshots.status IS 'GENERATED, REVIEWED, APPROVED or ARCHIVED.';
COMMENT ON COLUMN report_snapshots.report_data IS 'Values shown on the report (JSON); never changes.';
COMMENT ON COLUMN report_snapshots.mappings_used IS 'Question-CO and CO-PO mapping rows with version numbers used (JSON).';
COMMENT ON COLUMN report_snapshots.policy_used IS 'Copy of the policy values at generation time (JSON).';
COMMENT ON COLUMN report_snapshots.file_name IS 'Exported file name.';
COMMENT ON COLUMN report_snapshots.storage_key IS 'Where the exported file is stored.';
COMMENT ON COLUMN report_snapshots.file_hash IS 'SHA-256 of the exported file.';
COMMENT ON COLUMN report_snapshots.generated_by IS 'Reference to users.';
COMMENT ON COLUMN report_snapshots.generated_at IS 'When the report was generated.';
COMMENT ON COLUMN report_snapshots.archived_at IS 'When it was archived.';
COMMENT ON COLUMN report_snapshots.created_at IS 'When the row was created.';
COMMENT ON COLUMN report_snapshots.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN report_snapshots.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE roles IS 'Catalogue of role names used for role-based access control.';
COMMENT ON COLUMN roles.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN roles.name IS 'Role name, upper case: SYSTEM_ADMIN, HOD_REVIEWER, COURSE_FACULTY, STUDENT.';
COMMENT ON COLUMN roles.description IS 'What the role may do.';
COMMENT ON COLUMN roles.created_at IS 'When the row was created.';
COMMENT ON COLUMN roles.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN roles.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN roles.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE sections IS 'A class section (A, B...) of a department in one semester.';
COMMENT ON COLUMN sections.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN sections.department_id IS 'Reference to departments.';
COMMENT ON COLUMN sections.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN sections.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN sections.section_name IS 'Section label such as A.';
COMMENT ON COLUMN sections.created_at IS 'When the row was created.';
COMMENT ON COLUMN sections.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN sections.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN sections.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE semesters IS 'A semester inside an academic year.';
COMMENT ON COLUMN semesters.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN semesters.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN semesters.semester_number IS '1 to 12.';
COMMENT ON COLUMN semesters.start_date IS 'First day of the semester.';
COMMENT ON COLUMN semesters.end_date IS 'Last day of the semester.';
COMMENT ON COLUMN semesters.created_at IS 'When the row was created.';
COMMENT ON COLUMN semesters.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN semesters.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN semesters.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE student_co_results IS 'A student''s earned marks, maximum and percentage per CO for one calculation run; immutable.';
COMMENT ON COLUMN student_co_results.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN student_co_results.calculation_run_id IS 'Id of the calculation run that wrote the row.';
COMMENT ON COLUMN student_co_results.policy_version_id IS 'Reference to calculation_policy_versions.';
COMMENT ON COLUMN student_co_results.student_id IS 'Reference to students.';
COMMENT ON COLUMN student_co_results.course_id IS 'Reference to courses.';
COMMENT ON COLUMN student_co_results.course_outcome_id IS 'Reference to course_outcomes.';
COMMENT ON COLUMN student_co_results.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN student_co_results.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN student_co_results.earned_marks IS 'Marks earned on questions mapped to the CO.';
COMMENT ON COLUMN student_co_results.max_marks IS 'Maximum marks of those questions after the policy denominator rules.';
COMMENT ON COLUMN student_co_results.percentage_exact IS 'Earned / maximum * 100 before rounding.';
COMMENT ON COLUMN student_co_results.percentage IS 'Percentage after the policy rounding rule; NULL when the maximum is 0.';
COMMENT ON COLUMN student_co_results.mapped_question_count IS 'Number of questions that contributed.';
COMMENT ON COLUMN student_co_results.explanation IS 'Question-level evidence (JSON).';
COMMENT ON COLUMN student_co_results.calculated_at IS 'When the calculation ran.';
COMMENT ON COLUMN student_co_results.created_at IS 'When the row was created.';
COMMENT ON COLUMN student_co_results.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN student_co_results.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE student_marks IS 'One student''s mark for one question; keeps entered, zero, absent, withheld and exempt apart.';
COMMENT ON COLUMN student_marks.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN student_marks.student_id IS 'Reference to students.';
COMMENT ON COLUMN student_marks.assessment_id IS 'Reference to assessments.';
COMMENT ON COLUMN student_marks.question_id IS 'Reference to the related row.';
COMMENT ON COLUMN student_marks.obtained_marks IS 'Marks obtained, exact decimal; NULL unless the status is ENTERED. A row with 0 is a real zero.';
COMMENT ON COLUMN student_marks.max_marks IS 'Question maximum at the time of entry.';
COMMENT ON COLUMN student_marks.mark_status IS 'ENTERED, ABSENT, WITHHELD or EXEMPT; no row at all means the mark is missing.';
COMMENT ON COLUMN student_marks.entry_source IS 'MANUAL, IMPORT, PASTE or SYSTEM.';
COMMENT ON COLUMN student_marks.import_job_id IS 'Reference to import_jobs.';
COMMENT ON COLUMN student_marks.remarks IS 'Free-text note.';
COMMENT ON COLUMN student_marks.created_at IS 'When the row was created.';
COMMENT ON COLUMN student_marks.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN student_marks.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN student_marks.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE students IS 'A student identified by USN; marks always link to this id, never to a row position or a name.';
COMMENT ON COLUMN students.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN students.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN students.department_id IS 'Reference to departments.';
COMMENT ON COLUMN students.user_id IS 'Reference to users.';
COMMENT ON COLUMN students.usn IS 'University Seat Number, upper case, unique per institution among active students.';
COMMENT ON COLUMN students.full_name IS 'Student name (display only; never used to link marks).';
COMMENT ON COLUMN students.email IS 'Contact e-mail.';
COMMENT ON COLUMN students.admission_year IS 'Year of admission.';
COMMENT ON COLUMN students.current_semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN students.status IS 'ACTIVE, INACTIVE, DETAINED or GRADUATED.';
COMMENT ON COLUMN students.created_at IS 'When the row was created.';
COMMENT ON COLUMN students.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN students.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN students.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE survey_questions IS 'A question of a survey, optionally tied to a CO, with the rating values that count towards attainment.';
COMMENT ON COLUMN survey_questions.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN survey_questions.template_id IS 'Reference to survey_templates.';
COMMENT ON COLUMN survey_questions.sequence_no IS 'Order within the survey.';
COMMENT ON COLUMN survey_questions.question_text IS 'Question wording.';
COMMENT ON COLUMN survey_questions.question_type IS 'RATING, TEXT, MCQ or YES_NO.';
COMMENT ON COLUMN survey_questions.course_outcome_id IS 'Reference to course_outcomes.';
COMMENT ON COLUMN survey_questions.options IS 'Choices for MCQ questions (JSON).';
COMMENT ON COLUMN survey_questions.is_required IS 'Whether an answer is mandatory.';
COMMENT ON COLUMN survey_questions.counted_rating_values IS 'Ratings that count in the numerator; NULL means all. Captures the workbook Q6 rule as data.';
COMMENT ON COLUMN survey_questions.include_in_attainment IS 'Whether the question feeds indirect attainment.';
COMMENT ON COLUMN survey_questions.created_at IS 'When the row was created.';
COMMENT ON COLUMN survey_questions.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN survey_questions.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN survey_questions.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE survey_respondents IS 'Who has answered a survey (duplicate-response control); has no link to the answers, so anonymity holds.';
COMMENT ON COLUMN survey_respondents.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN survey_respondents.template_id IS 'Reference to survey_templates.';
COMMENT ON COLUMN survey_respondents.student_id IS 'Reference to students.';
COMMENT ON COLUMN survey_respondents.submitted_at IS 'When the student submitted.';
COMMENT ON COLUMN survey_respondents.created_at IS 'When the row was created.';
COMMENT ON COLUMN survey_respondents.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN survey_respondents.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE survey_responses IS 'One answer to one survey question; student_id is filled only for named surveys.';
COMMENT ON COLUMN survey_responses.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN survey_responses.template_id IS 'Reference to survey_templates.';
COMMENT ON COLUMN survey_responses.survey_question_id IS 'Reference to survey_questions.';
COMMENT ON COLUMN survey_responses.submission_id IS 'Random id grouping the answers of one submission; not derived from the student.';
COMMENT ON COLUMN survey_responses.student_id IS 'Reference to students.';
COMMENT ON COLUMN survey_responses.rating_value IS 'Chosen rating.';
COMMENT ON COLUMN survey_responses.text_value IS 'Free-text answer.';
COMMENT ON COLUMN survey_responses.choice_value IS 'Chosen MCQ or yes/no option.';
COMMENT ON COLUMN survey_responses.submitted_at IS 'When the answer was stored.';
COMMENT ON COLUMN survey_responses.created_at IS 'When the row was created.';
COMMENT ON COLUMN survey_responses.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN survey_responses.updated_by IS 'User who made the last change (from the app.user_id session setting).';

COMMENT ON TABLE survey_templates IS 'A course-end survey definition: default templates and the course surveys cloned from them, with rating scale, window and anonymity mode.';
COMMENT ON COLUMN survey_templates.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN survey_templates.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN survey_templates.parent_template_id IS 'Default template this survey was cloned from.';
COMMENT ON COLUMN survey_templates.course_id IS 'Reference to courses.';
COMMENT ON COLUMN survey_templates.academic_year_id IS 'Reference to academic_years.';
COMMENT ON COLUMN survey_templates.semester_id IS 'Reference to semesters.';
COMMENT ON COLUMN survey_templates.section_id IS 'Reference to sections.';
COMMENT ON COLUMN survey_templates.name IS 'Survey name.';
COMMENT ON COLUMN survey_templates.description IS 'What the survey is for and any rules to confirm.';
COMMENT ON COLUMN survey_templates.version_no IS 'Version of the template.';
COMMENT ON COLUMN survey_templates.status IS 'DRAFT, PUBLISHED, CLOSED or ARCHIVED; only PUBLISHED accepts answers.';
COMMENT ON COLUMN survey_templates.anonymity_mode IS 'NAMED stores student_id on answers; ANONYMOUS never does.';
COMMENT ON COLUMN survey_templates.rating_scale IS 'JSON list of rating values and labels, for example 0 Zero (No Ability) to 4 Four (High Ability).';
COMMENT ON COLUMN survey_templates.opens_at IS 'Start of the response window.';
COMMENT ON COLUMN survey_templates.closes_at IS 'End of the response window.';
COMMENT ON COLUMN survey_templates.is_default IS 'True for a reusable default template.';
COMMENT ON COLUMN survey_templates.created_at IS 'When the row was created.';
COMMENT ON COLUMN survey_templates.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN survey_templates.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN survey_templates.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE user_role IS 'Grants a role to a user, optionally limited to a department, course or section.';
COMMENT ON COLUMN user_role.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN user_role.user_id IS 'Reference to users.';
COMMENT ON COLUMN user_role.role_id IS 'Reference to roles.';
COMMENT ON COLUMN user_role.scope_type IS 'GLOBAL, DEPARTMENT, COURSE or SECTION; the matching scope column must be filled.';
COMMENT ON COLUMN user_role.department_id IS 'Reference to departments.';
COMMENT ON COLUMN user_role.course_id IS 'Reference to courses.';
COMMENT ON COLUMN user_role.section_id IS 'Reference to sections.';
COMMENT ON COLUMN user_role.assigned_at IS 'When the role was granted.';
COMMENT ON COLUMN user_role.revoked_at IS 'When the grant ended; NULL while active.';
COMMENT ON COLUMN user_role.created_at IS 'When the row was created.';
COMMENT ON COLUMN user_role.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN user_role.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN user_role.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

COMMENT ON TABLE users IS 'A person who logs in: administrator, HOD/reviewer, faculty or student.';
COMMENT ON COLUMN users.id IS 'Primary key (UUID, generated by the database).';
COMMENT ON COLUMN users.institution_id IS 'Reference to institutions.';
COMMENT ON COLUMN users.department_id IS 'Reference to departments.';
COMMENT ON COLUMN users.full_name IS 'Display name.';
COMMENT ON COLUMN users.email IS 'Login e-mail, lower case, unique within the institution.';
COMMENT ON COLUMN users.password_hash IS 'Password hash; NULL when login is by institutional SSO.';
COMMENT ON COLUMN users.phone IS 'Contact number.';
COMMENT ON COLUMN users.status IS 'ACTIVE, INACTIVE or LOCKED.';
COMMENT ON COLUMN users.mfa_enabled IS 'Whether multi-factor login is on.';
COMMENT ON COLUMN users.last_login_at IS 'Most recent successful login.';
COMMENT ON COLUMN users.created_at IS 'When the row was created.';
COMMENT ON COLUMN users.updated_at IS 'When the row was last changed; maintained by a trigger.';
COMMENT ON COLUMN users.updated_by IS 'User who made the last change (from the app.user_id session setting).';
COMMENT ON COLUMN users.deleted_at IS 'Soft delete marker; NULL means the row is active. Academic data is never hard-deleted.';

