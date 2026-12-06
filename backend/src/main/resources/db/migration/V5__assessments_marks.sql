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
