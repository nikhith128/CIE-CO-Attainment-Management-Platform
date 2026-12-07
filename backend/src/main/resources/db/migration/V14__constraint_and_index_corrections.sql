-- V14: constraint and index corrections found by the database audit.
--
-- Every statement is forward-only and additive: no applied migration is edited. Constraints that
-- could already be violated by historical rows are added NOT VALID so the upgrade cannot fail;
-- they still reject all new bad rows. Run VALIDATE CONSTRAINT after cleaning old data.
--
-- Deliberately NOT changed here (owner decision: leave unresolved academic values as-is):
--   * V6 missing/absent/withheld/exempt rules, summative_source, po_pso_combine_rule,
--     co_average_blank_rule defaults (OQ-04/05/07/08/26)
--   * V10 seed values (the applied seed migration cannot be edited; see ADR-010)
--   * breaking renames (user_role -> user_roles, scope enums, audit column names)

-- ---------------------------------------------------------------- identity / RBAC
-- A revoked grant must not block re-granting the same role/scope. The original predicate only
-- excluded soft-deleted rows, so revoked grants kept the natural key occupied.
DROP INDEX uq_user_role_grant;
CREATE UNIQUE INDEX uq_user_role_grant ON user_role
    (user_id, role_id, scope_type, department_id, course_id, section_id) NULLS NOT DISTINCT
    WHERE deleted_at IS NULL AND revoked_at IS NULL;

-- ---------------------------------------------------------------- calculation policy
-- Documented order is strict: 50/60/70 defines non-overlapping bands (<50, [50,60), ...).
ALTER TABLE calculation_policy_versions DROP CONSTRAINT ck_policy_thresholds;
ALTER TABLE calculation_policy_versions ADD CONSTRAINT ck_policy_thresholds CHECK (
    threshold_level_1 BETWEEN 0 AND 100
    AND threshold_level_1 < threshold_level_2
    AND threshold_level_2 < threshold_level_3
    AND threshold_level_3 <= 100
) NOT VALID;

-- Excel ROUNDUP is the confirmed rule (AGENTS.md section 7.1). HALF_UP and TRUNCATE are not
-- allowed for new policies; the Java enum keeps them so historical rows remain readable.
ALTER TABLE calculation_policy_versions DROP CONSTRAINT ck_policy_rounding;
ALTER TABLE calculation_policy_versions ADD CONSTRAINT ck_policy_rounding CHECK (
    rounding_mode = 'ROUNDUP' AND rounding_decimals BETWEEN 0 AND 6
) NOT VALID;

-- ---------------------------------------------------------------- assessments / marks
-- BEST_OF with a NULL pick_count used to pass the CHECK (NULL evaluates as unknown) and the
-- totals view then dropped the whole group. Require a positive count for BEST_OF, and reject
-- nonsense counts on every other rule.
ALTER TABLE question_choice_groups DROP CONSTRAINT ck_choice_groups_pick;
ALTER TABLE question_choice_groups ADD CONSTRAINT ck_choice_groups_pick CHECK (
    (pick_count IS NULL OR pick_count >= 1)
    AND (selection_rule <> 'BEST_OF' OR pick_count IS NOT NULL)
) NOT VALID;

-- docs/09 section 8.1 keeps NOT_ENTERED as an explicit status; absence of a row remains the
-- normal representation, but the explicit value must not be rejected.
ALTER TABLE student_marks DROP CONSTRAINT ck_student_marks_status;
ALTER TABLE student_marks ADD CONSTRAINT ck_student_marks_status CHECK (
    mark_status IN ('NOT_ENTERED', 'ENTERED', 'ABSENT', 'WITHHELD', 'EXEMPT')
);

ALTER TABLE import_jobs DROP CONSTRAINT ck_import_jobs_done;
ALTER TABLE import_jobs ADD CONSTRAINT ck_import_jobs_done CHECK (
    completed_at IS NULL OR (started_at IS NOT NULL AND completed_at >= started_at)
) NOT VALID;

-- ---------------------------------------------------------------- course end survey
-- The documented CES scale is 0-4 (V10 seeds exactly those labels); 5-10 corrupted indirect
-- attainment.
ALTER TABLE survey_responses DROP CONSTRAINT ck_survey_responses_rating;
ALTER TABLE survey_responses ADD CONSTRAINT ck_survey_responses_rating CHECK (
    rating_value IS NULL OR rating_value BETWEEN 0 AND 4
) NOT VALID;

-- Validate the rating scale payload itself, not just that it is an array.
CREATE OR REPLACE FUNCTION validate_rating_scale() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_item jsonb;
BEGIN
    IF NEW.rating_scale IS NULL THEN
        RETURN NEW;
    END IF;
    IF jsonb_typeof(NEW.rating_scale) <> 'array' THEN
        RAISE EXCEPTION 'rating_scale must be a JSON array'
            USING ERRCODE = 'check_violation';
    END IF;
    FOR v_item IN SELECT * FROM jsonb_array_elements(NEW.rating_scale) LOOP
        -- IS DISTINCT FROM (not <>) so a missing key (NULL) is rejected instead of slipping through.
        IF jsonb_typeof(v_item -> 'value') IS DISTINCT FROM 'number' THEN
            RAISE EXCEPTION 'rating_scale element % has no numeric "value"', v_item
                USING ERRCODE = 'check_violation';
        END IF;
        IF (v_item ->> 'value')::numeric < 0 OR (v_item ->> 'value')::numeric > 4 THEN
            RAISE EXCEPTION 'rating_scale values must be between 0 and 4 (got %)', v_item ->> 'value'
                USING ERRCODE = 'check_violation';
        END IF;
    END LOOP;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_survey_templates_scale BEFORE INSERT OR UPDATE ON survey_templates
    FOR EACH ROW EXECUTE FUNCTION validate_rating_scale();

-- ---------------------------------------------------------------- results
-- docs/09 section 9.4 keys attainment by (run, CO). section_id in the key allowed several rows
-- for the same CO inside one run, so reports had to pick one arbitrarily.
DROP INDEX uq_cca_run;
CREATE UNIQUE INDEX uq_cca_run ON course_co_attainment (calculation_run_id, course_outcome_id);

-- A combined PO/PSO grade is unapproved (OQ-07, docs/09 section 9.6). Keep only the documented
-- direct and indirect bases until a decision record approves COMBINED.
ALTER TABLE po_pso_results DROP CONSTRAINT ck_ppr_basis;
ALTER TABLE po_pso_results ADD CONSTRAINT ck_ppr_basis CHECK (basis IN ('DIRECT', 'INDIRECT')) NOT VALID;

-- ---------------------------------------------------------------- audit
-- The CHECK rejected the documented examples (MARKS_UPDATED, POLICY_ACTIVATED), forcing a lossy
-- OTHER. Extend it to the documented action vocabulary.
ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_logs_action;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_logs_action CHECK (action_type IN
    ('INSERT','UPDATE','DELETE','SOFT_DELETE','LOGIN','LOGOUT','IMPORT','PUBLISH','LOCK','UNLOCK',
     'APPROVE','EXPORT','MARKS_UPDATED','POLICY_ACTIVATED','OTHER'));

-- ---------------------------------------------------------------- auth
-- Logging out after the token expiry is a normal no-op, not a constraint violation.
ALTER TABLE auth_token_revocations DROP CONSTRAINT ck_auth_token_revocations_expiry;
ALTER TABLE auth_token_revocations ADD CONSTRAINT ck_auth_token_revocations_expiry CHECK (expires_at >= revoked_at);

-- ---------------------------------------------------------------- missing indexes
-- docs/09 section 14 plus the "every foreign key is indexed" rule.
CREATE INDEX ix_audit_institution ON audit_logs (institution_id, occurred_at DESC);

CREATE INDEX ix_assessments_type ON assessments (assessment_type);
CREATE INDEX ix_assessments_status ON assessments (status);
CREATE INDEX ix_assessments_year ON assessments (academic_year_id);
CREATE INDEX ix_assessments_semester ON assessments (semester_id);
CREATE INDEX ix_assessments_section ON assessments (section_id) WHERE section_id IS NOT NULL;

CREATE INDEX ix_enrollments_status ON enrollments (status) WHERE deleted_at IS NULL;
CREATE INDEX ix_enrollments_section ON enrollments (section_id) WHERE section_id IS NOT NULL;

CREATE INDEX ix_attendance_student ON attendance (student_id);
CREATE INDEX ix_attendance_assessment ON attendance (assessment_id) WHERE assessment_id IS NOT NULL;
CREATE INDEX ix_attendance_import ON attendance (import_job_id) WHERE import_job_id IS NOT NULL;

CREATE INDEX ix_assessment_config_course ON assessment_config (course_id) WHERE course_id IS NOT NULL;

CREATE INDEX ix_policy_approved_by ON calculation_policy_versions (approved_by) WHERE approved_by IS NOT NULL;

CREATE INDEX ix_cpm_po ON co_po_mappings (program_outcome_id) WHERE program_outcome_id IS NOT NULL;
CREATE INDEX ix_cpm_pso ON co_po_mappings (program_specific_outcome_id) WHERE program_specific_outcome_id IS NOT NULL;

CREATE INDEX ix_action_plans_institution ON action_plans (institution_id);
CREATE INDEX ix_action_plans_course_outcome ON action_plans (course_outcome_id) WHERE course_outcome_id IS NOT NULL;
CREATE INDEX ix_action_plans_program_outcome ON action_plans (program_outcome_id) WHERE program_outcome_id IS NOT NULL;
CREATE INDEX ix_action_plans_previous ON action_plans (previous_plan_id) WHERE previous_plan_id IS NOT NULL;
CREATE INDEX ix_action_plans_run ON action_plans (calculation_run_id) WHERE calculation_run_id IS NOT NULL;
CREATE INDEX ix_action_plan_actions_status ON action_plan_actions (status);

CREATE INDEX ix_report_run ON report_snapshots (calculation_run_id) WHERE calculation_run_id IS NOT NULL;
CREATE INDEX ix_report_snapshots_policy ON report_snapshots (policy_version_id) WHERE policy_version_id IS NOT NULL;

CREATE INDEX ix_survey_respondents_student ON survey_respondents (student_id);
CREATE INDEX ix_survey_responses_student ON survey_responses (student_id) WHERE student_id IS NOT NULL;

CREATE INDEX ix_import_jobs_course ON import_jobs (course_id) WHERE course_id IS NOT NULL;
CREATE INDEX ix_import_jobs_assessment ON import_jobs (assessment_id) WHERE assessment_id IS NOT NULL;
CREATE INDEX ix_import_jobs_uploaded_by ON import_jobs (uploaded_by) WHERE uploaded_by IS NOT NULL;

CREATE INDEX ix_students_semester ON students (current_semester_id) WHERE current_semester_id IS NOT NULL;
CREATE INDEX ix_course_faculty_year ON course_faculty (academic_year_id);
CREATE INDEX ix_course_faculty_semester ON course_faculty (semester_id);
CREATE INDEX ix_course_faculty_section ON course_faculty (section_id) WHERE section_id IS NOT NULL;
CREATE INDEX ix_sections_year ON sections (academic_year_id);
CREATE INDEX ix_survey_templates_parent ON survey_templates (parent_template_id) WHERE parent_template_id IS NOT NULL;
CREATE INDEX ix_survey_templates_year ON survey_templates (academic_year_id) WHERE academic_year_id IS NOT NULL;

-- ---------------------------------------------------------------- marks totals view
-- Only ENTERED marks count. The previous COALESCE(obtained_marks, 0) silently turned missing /
-- absent / withheld / exempt into a real zero, which changed which BEST_OF option won
-- (AGENTS.md section 5 rule 9). NULL option sums now rank last instead of counting as zero.
CREATE OR REPLACE VIEW v_assessment_student_totals AS
WITH sa AS (
    SELECT DISTINCT student_id, assessment_id FROM student_marks WHERE deleted_at IS NULL
), opt AS (
    SELECT sa.student_id, sa.assessment_id, q.choice_group_id, COALESCE(q.option_key, q.question_label) AS option_key,
           SUM(m.obtained_marks) AS option_sum
      FROM sa
      JOIN assessment_questions q ON q.assessment_id = sa.assessment_id AND q.deleted_at IS NULL
      LEFT JOIN student_marks m ON m.student_id = sa.student_id AND m.question_id = q.id
                                AND m.deleted_at IS NULL AND m.mark_status = 'ENTERED'
     GROUP BY sa.student_id, sa.assessment_id, q.choice_group_id, COALESCE(q.option_key, q.question_label)
), ranked AS (
    SELECT o.*, g.selection_rule, g.pick_count,
           ROW_NUMBER() OVER (PARTITION BY o.student_id, o.assessment_id, o.choice_group_id
                              ORDER BY o.option_sum DESC NULLS LAST, o.option_key) AS rn
      FROM opt o
      LEFT JOIN question_choice_groups g ON g.id = o.choice_group_id AND g.deleted_at IS NULL
)
SELECT r.student_id, r.assessment_id,
       SUM(r.option_sum) FILTER (WHERE r.choice_group_id IS NULL
                                    OR r.selection_rule IN ('MANDATORY','ALL')
                                    OR (r.selection_rule = 'BEST_OF' AND r.rn <= r.pick_count)) AS total_marks,
       COALESCE(bool_or(r.selection_rule = 'CUSTOM'), false) AS has_custom_group
  FROM ranked r
 GROUP BY r.student_id, r.assessment_id;
