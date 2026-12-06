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
