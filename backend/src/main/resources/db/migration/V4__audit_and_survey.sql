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
