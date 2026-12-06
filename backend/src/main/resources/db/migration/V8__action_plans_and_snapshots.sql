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
