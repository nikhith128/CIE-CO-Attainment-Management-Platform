-- Constraint and behaviour tests. Run on a database that has V1..V10 and db/seed/reference_dataset.sql:
--   psql -v ON_ERROR_STOP=1 -f db/tests/constraints_test.sql
-- Everything runs in one transaction that is rolled back at the end. Any failed check aborts with an error.

BEGIN;

CREATE FUNCTION pg_temp.expect_error(p_label text, p_sql text, p_fragment text DEFAULT NULL) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    BEGIN
        EXECUTE p_sql;
    EXCEPTION WHEN OTHERS THEN
        IF p_fragment IS NOT NULL AND position(lower(p_fragment) IN lower(SQLERRM)) = 0 THEN
            RAISE EXCEPTION 'FAIL: % -- rejected, but with unexpected error: %', p_label, SQLERRM;
        END IF;
        RAISE NOTICE 'PASS (rejected): %', p_label;
        RETURN;
    END;
    RAISE EXCEPTION 'FAIL: % -- statement was accepted but must be rejected', p_label;
END $$;

CREATE FUNCTION pg_temp.expect_ok(p_label text, p_sql text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE p_sql;
    RAISE NOTICE 'PASS (accepted): %', p_label;
EXCEPTION WHEN OTHERS THEN
    RAISE EXCEPTION 'FAIL: % -- should be accepted but got: %', p_label, SQLERRM;
END $$;

CREATE FUNCTION pg_temp.assert_true(p_label text, p_cond boolean) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    IF p_cond IS NOT TRUE THEN RAISE EXCEPTION 'FAIL: %', p_label; END IF;
    RAISE NOTICE 'PASS: %', p_label;
END $$;

-- ids used below
CREATE TEMP TABLE ids AS SELECT
    '00000000-0000-4000-8000-000000000001'::uuid AS inst,
    '00000000-0000-4000-8000-000000000010'::uuid AS dept,
    '00000000-0000-4000-8000-000000000020'::uuid AS ay,
    '00000000-0000-4000-8000-000000000030'::uuid AS sem,
    '00000000-0000-4000-8000-000000000050'::uuid AS course,
    '00000000-0000-4000-8000-000000000102'::uuid AS faculty,
    '00000000-0000-4000-8000-000000000103'::uuid AS hod;

-- ===================================================================== Member 1 "done when"
SELECT pg_temp.expect_error('duplicate USN in same institution',
  $$INSERT INTO students (institution_id, department_id, usn, full_name) SELECT inst, dept, 'SYN001', 'Dup' FROM ids$$, 'uq_students_usn');
SELECT pg_temp.expect_error('USN must be normalised (lower case rejected)',
  $$INSERT INTO students (institution_id, department_id, usn, full_name) SELECT inst, dept, 'syn900', 'Lower' FROM ids$$, 'ck_students_usn');
SELECT pg_temp.expect_error('duplicate enrollment',
  $$INSERT INTO enrollments (student_id, course_id, academic_year_id, semester_id)
    SELECT s.id, course, ay, sem FROM ids, students s WHERE s.usn = 'SYN001'$$, 'uq_enrollments');
SELECT pg_temp.expect_error('duplicate user email in institution',
  $$INSERT INTO users (institution_id, full_name, email) SELECT inst, 'X', 'faculty@demo.test' FROM ids$$, 'uq_users_email');
SELECT pg_temp.expect_error('role scope inconsistent (COURSE scope without course)',
  $$INSERT INTO user_role (user_id, role_id, scope_type) SELECT faculty, r.id, 'COURSE' FROM ids, roles r WHERE r.name = 'COURSE_FACULTY'$$, 'ck_user_role_scope');
SELECT pg_temp.expect_ok('course-scoped role grant',
  $$INSERT INTO user_role (user_id, role_id, scope_type, course_id) SELECT faculty, r.id, 'COURSE', course FROM ids, roles r WHERE r.name = 'COURSE_FACULTY'$$);
SELECT pg_temp.expect_error('same role grant twice',
  $$INSERT INTO user_role (user_id, role_id, scope_type, course_id) SELECT faculty, r.id, 'COURSE', course FROM ids, roles r WHERE r.name = 'COURSE_FACULTY'$$, 'uq_user_role_grant');
SELECT pg_temp.expect_ok('course can have 5 COs or 6 COs (count is data, not schema)',
  $$INSERT INTO courses (department_id, course_code, course_name, expected_co_count) SELECT dept, 'FIVECO', 'Five CO course', 5 FROM ids;
    INSERT INTO course_outcomes (course_id, co_number, co_code, statement)
    SELECT c.id, n, 'CO' || n, 's' FROM courses c, generate_series(1,5) n WHERE c.course_code = 'FIVECO'$$);

-- soft delete frees the unique key
UPDATE students SET deleted_at = now() WHERE usn = 'SYN012';
SELECT pg_temp.expect_ok('USN reusable after soft delete',
  $$INSERT INTO students (institution_id, department_id, usn, full_name) SELECT inst, dept, 'SYN012', 'Reused' FROM ids$$);

-- audit trigger records the soft delete with the reason from session context
SELECT pg_temp.assert_true('row audit captured the soft delete',
  EXISTS (SELECT 1 FROM audit_logs WHERE entity_name = 'students' AND action_type = 'SOFT_DELETE'));
SELECT pg_temp.expect_error('audit_logs cannot be updated',  $$UPDATE audit_logs SET reason = 'edited'$$, 'append-only');
SELECT pg_temp.expect_error('audit_logs cannot be deleted',  $$DELETE FROM audit_logs$$, 'append-only');

-- ===================================================================== survey: named and anonymous
CREATE TEMP TABLE sv AS
WITH named AS (
  INSERT INTO survey_templates (institution_id, course_id, academic_year_id, semester_id, name, status, anonymity_mode, rating_scale)
  SELECT inst, course, ay, sem, 'Named survey', 'PUBLISHED', 'NAMED', '[{"value":0,"label":"x"}]' FROM ids RETURNING id),
anon AS (
  INSERT INTO survey_templates (institution_id, course_id, academic_year_id, semester_id, name, status, anonymity_mode, rating_scale)
  SELECT inst, course, ay, sem, 'Anon survey', 'PUBLISHED', 'ANONYMOUS', '[{"value":0,"label":"x"}]' FROM ids RETURNING id),
closed AS (
  INSERT INTO survey_templates (institution_id, course_id, academic_year_id, semester_id, name, status, anonymity_mode, rating_scale)
  SELECT inst, course, ay, sem, 'Closed survey', 'CLOSED', 'NAMED', '[{"value":0,"label":"x"}]' FROM ids RETURNING id),
qn AS (INSERT INTO survey_questions (template_id, sequence_no, question_text) SELECT id, 1, 'Q' FROM named RETURNING id, template_id),
qa AS (INSERT INTO survey_questions (template_id, sequence_no, question_text) SELECT id, 1, 'Q' FROM anon  RETURNING id, template_id),
qc AS (INSERT INTO survey_questions (template_id, sequence_no, question_text) SELECT id, 1, 'Q' FROM closed RETURNING id, template_id)
SELECT (SELECT id FROM named) named_t, (SELECT id FROM anon) anon_t, (SELECT id FROM closed) closed_t,
       (SELECT id FROM qn) q_named, (SELECT id FROM qa) q_anon, (SELECT id FROM qc) q_closed;

SELECT pg_temp.expect_ok('named survey answer with student',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, student_id, rating_value)
    SELECT named_t, q_named, gen_random_uuid(), (SELECT id FROM students WHERE usn='SYN001'), 3 FROM sv$$);
SELECT pg_temp.expect_error('named survey: same student answers same question twice',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, student_id, rating_value)
    SELECT named_t, q_named, gen_random_uuid(), (SELECT id FROM students WHERE usn='SYN001'), 2 FROM sv$$, 'uq_survey_responses_named');
SELECT pg_temp.expect_error('named survey: student required',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, rating_value) SELECT named_t, q_named, gen_random_uuid(), 3 FROM sv$$, 'student_id is required');
SELECT pg_temp.expect_ok('anonymous survey answer without student',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, rating_value) SELECT anon_t, q_anon, gen_random_uuid(), 4 FROM sv$$);
SELECT pg_temp.expect_error('anonymous survey: student_id must stay NULL',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, student_id, rating_value)
    SELECT anon_t, q_anon, gen_random_uuid(), (SELECT id FROM students WHERE usn='SYN002'), 4 FROM sv$$, 'must be NULL');
SELECT pg_temp.expect_ok('respondent ledger entry (duplicate-response control)',
  $$INSERT INTO survey_respondents (template_id, student_id) SELECT anon_t, (SELECT id FROM students WHERE usn='SYN001') FROM sv$$);
SELECT pg_temp.expect_error('same student cannot respond twice to one survey',
  $$INSERT INTO survey_respondents (template_id, student_id) SELECT anon_t, (SELECT id FROM students WHERE usn='SYN001') FROM sv$$, 'uq_survey_respondents');
SELECT pg_temp.expect_error('answer to a question of another template',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, rating_value) SELECT anon_t, q_named, gen_random_uuid(), 4 FROM sv$$, 'does not belong');
SELECT pg_temp.expect_error('closed survey rejects responses',
  $$INSERT INTO survey_responses (template_id, survey_question_id, submission_id, student_id, rating_value)
    SELECT closed_t, q_closed, gen_random_uuid(), (SELECT id FROM students WHERE usn='SYN003'), 3 FROM sv$$, 'not accepting');
SELECT pg_temp.assert_true('anonymous answers carry no link to a student',
  NOT EXISTS (SELECT 1 FROM survey_responses r JOIN sv ON r.template_id = sv.anon_t WHERE r.student_id IS NOT NULL));

-- ===================================================================== Member 2: marks
CREATE TEMP TABLE mk AS
SELECT s.id AS student_id, a.id AS assessment_id, q.id AS question_id, q.max_marks
  FROM students s, assessments a, assessment_questions q, ids
 WHERE s.usn = 'SYN001' AND a.assessment_name = 'CIE-I' AND a.course_id = ids.course AND q.assessment_id = a.id AND q.question_label = '1a';

SELECT pg_temp.expect_error('duplicate student + assessment + question mark',
  $$INSERT INTO student_marks (student_id, assessment_id, question_id, obtained_marks, max_marks) SELECT student_id, assessment_id, question_id, 1, max_marks FROM mk$$, 'uq_student_marks');
SELECT pg_temp.expect_error('negative marks',
  $$UPDATE student_marks SET obtained_marks = -1 WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id))$$, 'ck_student_marks_value');
SELECT pg_temp.expect_error('marks above maximum',
  $$UPDATE student_marks SET obtained_marks = max_marks + 0.5 WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id))$$, 'ck_student_marks_value');
SELECT pg_temp.expect_error('ENTERED without a value (missing must not look like entered)',
  $$UPDATE student_marks SET obtained_marks = NULL WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id))$$, 'ck_student_marks_value');
SELECT pg_temp.expect_error('ABSENT with a number',
  $$UPDATE student_marks SET mark_status = 'ABSENT' WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id))$$, 'ck_student_marks_value');
SELECT pg_temp.expect_ok('a real zero is allowed (ENTERED, 0)',
  $$UPDATE student_marks SET obtained_marks = 0 WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id))$$);
SELECT pg_temp.assert_true('zero, absent and withheld are distinct in the data',
  (SELECT count(DISTINCT (mark_status, obtained_marks IS NULL)) FROM student_marks) >= 3);
SELECT pg_temp.expect_error('question from a different assessment',
  $$INSERT INTO student_marks (student_id, assessment_id, question_id, obtained_marks, max_marks)
    SELECT mk.student_id, (SELECT id FROM assessments WHERE assessment_name = 'CIE-II' LIMIT 1), mk.question_id, 1, mk.max_marks FROM mk$$, 'fk_student_marks_question');
SELECT pg_temp.expect_error('unknown mark status',
  $$UPDATE student_marks SET mark_status = 'BLANK', obtained_marks = NULL WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id))$$, 'ck_student_marks_status');

-- audit & updated_* columns
SELECT pg_temp.assert_true('marks changes are audited',
  EXISTS (SELECT 1 FROM audit_logs WHERE entity_name = 'student_marks' AND action_type = 'UPDATE'));
SELECT set_config('app.user_id', '00000000-0000-4000-8000-000000000102', true);
UPDATE student_marks SET remarks = 'checked' WHERE id = (SELECT m.id FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id));
SELECT pg_temp.assert_true('updated_by filled from app.user_id',
  (SELECT m.updated_by FROM student_marks m JOIN mk USING (student_id, assessment_id, question_id)) = '00000000-0000-4000-8000-000000000102');
SELECT set_config('app.user_id', '', true);

-- attendance
SELECT pg_temp.expect_error('attended above conducted',
  $$UPDATE attendance SET attended_classes = conducted_classes + 1 WHERE id = (SELECT id FROM attendance LIMIT 1)$$, 'ck_attendance_counts');
SELECT pg_temp.expect_error('duplicate attendance row',
  $$INSERT INTO attendance (student_id, course_id, academic_year_id, semester_id, assessment_id, attended_classes, conducted_classes)
    SELECT student_id, course_id, academic_year_id, semester_id, assessment_id, 1, 2 FROM attendance LIMIT 1$$, 'uq_attendance');
SELECT pg_temp.expect_ok('zero conducted classes gives NULL percentage, no division error',
  $$INSERT INTO attendance (student_id, course_id, academic_year_id, semester_id, attended_classes, conducted_classes)
    SELECT s.id, course, ay, sem, 0, 0 FROM ids, students s WHERE s.usn = 'SYN002'$$);
SELECT pg_temp.assert_true('attendance percent derived',
  (SELECT attendance_percent FROM attendance WHERE conducted_classes = 0 LIMIT 1) IS NULL
  AND (SELECT count(*) FROM attendance WHERE conducted_classes = 25 AND attendance_percent = round(attended_classes * 100.0 / 25, 2)) > 0);

-- import jobs / idempotency
SELECT pg_temp.expect_ok('import job with idempotency key',
  $$INSERT INTO import_jobs (institution_id, import_type, file_name, idempotency_key) SELECT inst, 'CIE_MARKS', 'a.xlsx', 'retry-1' FROM ids$$);
SELECT pg_temp.expect_error('same idempotency key twice',
  $$INSERT INTO import_jobs (institution_id, import_type, file_name, idempotency_key) SELECT inst, 'CIE_MARKS', 'a.xlsx', 'retry-1' FROM ids$$, 'uq_import_jobs_idem');

-- ===================================================================== CIE templates need no schema change
SELECT pg_temp.assert_true('three CIE assessments exist, built from configuration',
  (SELECT count(*) FROM assessments a WHERE a.config_id IS NOT NULL AND a.assessment_type IN ('CIE_I','CIE_II','CIE_III')) = 3);
SELECT pg_temp.assert_true('each CIE assessment max = sum of group winners (50 / 25 / 25)',
  (SELECT bool_and(a.max_marks = g.total)
     FROM assessments a
     JOIN (SELECT gq.assessment_id, SUM(gq.best) AS total
             FROM (SELECT q.assessment_id, q.choice_group_id, MAX(o.s) AS best
                     FROM assessment_questions q
                     JOIN (SELECT assessment_id, choice_group_id, option_key, SUM(max_marks) s
                             FROM assessment_questions GROUP BY 1,2,3) o
                       ON o.assessment_id = q.assessment_id AND o.choice_group_id = q.choice_group_id AND o.option_key = q.option_key
                    GROUP BY 1,2) gq GROUP BY 1) g ON g.assessment_id = a.id
    WHERE a.assessment_type IN ('CIE_I','CIE_II','CIE_III')));
-- independent re-computation of the totals view (different SQL shape, same rule)
SELECT pg_temp.assert_true('v_assessment_student_totals equals independent best-of computation for every student',
  NOT EXISTS (
    SELECT 1 FROM v_assessment_student_totals t
    JOIN (SELECT x.student_id, x.assessment_id, SUM(x.best) AS expected
            FROM (SELECT o.student_id, o.assessment_id, o.choice_group_id,
                         MAX(o.s) AS best
                    FROM (SELECT m.student_id, q.assessment_id, q.choice_group_id, q.option_key,
                                 SUM(COALESCE(m.obtained_marks,0)) AS s
                            FROM student_marks m JOIN assessment_questions q ON q.id = m.question_id
                           WHERE m.deleted_at IS NULL GROUP BY 1,2,3,4) o
                   GROUP BY 1,2,3) x GROUP BY 1,2) e USING (student_id, assessment_id)
    WHERE t.total_marks IS DISTINCT FROM e.expected));
SELECT pg_temp.assert_true('absent student scores 0 total (not a hidden mark)',
  (SELECT t.total_marks FROM v_assessment_student_totals t
     JOIN students s ON s.id = t.student_id JOIN assessments a ON a.id = t.assessment_id
    WHERE s.usn = 'SYN011' AND a.assessment_name = 'CIE-II') = 0);
SELECT pg_temp.expect_error('choice group of another assessment',
  $$UPDATE assessment_questions SET choice_group_id = (SELECT id FROM question_choice_groups WHERE assessment_id <> assessment_questions.assessment_id LIMIT 1)
    WHERE id = (SELECT id FROM assessment_questions LIMIT 1)$$, 'fk_assessment_questions_group');
SELECT pg_temp.expect_error('assessment configuration version cannot be edited',
  $$UPDATE assessment_config SET max_marks = 99 WHERE institution_id IS NULL AND assessment_type = 'CIE_I'$$, 'append-only');

-- ===================================================================== versioning: never overwrite
CREATE TEMP TABLE qm AS
SELECT m.id, m.question_id, m.course_outcome_id FROM question_co_mapping m ORDER BY m.id LIMIT 1;
SELECT pg_temp.expect_error('question-CO mapping cannot be edited in place',
  $$UPDATE question_co_mapping SET mapping_weight = 2 WHERE id = (SELECT id FROM qm)$$, 'append-only');
SELECT pg_temp.expect_error('question-CO mapping cannot be deleted',
  $$DELETE FROM question_co_mapping WHERE id = (SELECT id FROM qm)$$, 'append-only');
SELECT pg_temp.expect_error('two current mappings for the same question and CO',
  $$INSERT INTO question_co_mapping (question_id, course_outcome_id, version_no) SELECT question_id, course_outcome_id, 99 FROM qm$$, 'uq_qcm_current');
SELECT new_question_co_version(question_id, course_outcome_id, 2.0, 'rebalanced') FROM qm;
SELECT pg_temp.assert_true('new version created (v2 current, v1 closed, history kept)',
  (SELECT count(*) FROM question_co_mapping m JOIN qm USING (question_id, course_outcome_id)) = 2
  AND (SELECT count(*) FROM question_co_mapping m JOIN qm USING (question_id, course_outcome_id) WHERE m.superseded_at IS NULL AND m.version_no = 2 AND m.mapping_weight = 2.0) = 1
  AND (SELECT count(*) FROM question_co_mapping m JOIN qm USING (question_id, course_outcome_id) WHERE m.superseded_at IS NOT NULL AND m.version_no = 1) = 1);

SELECT pg_temp.expect_error('CO-PO strength above 3',
  $$INSERT INTO co_po_mappings (course_outcome_id, program_outcome_id, strength)
    SELECT co.id, po.id, 4 FROM course_outcomes co, program_outcomes po, ids WHERE co.course_id = ids.course AND po.po_code = 'PO12' AND po.institution_id = ids.inst LIMIT 1$$, 'ck_cpm_strength');
SELECT pg_temp.expect_error('CO-PO mapping must point at exactly one of PO / PSO',
  $$INSERT INTO co_po_mappings (course_outcome_id, strength) SELECT id, 1 FROM course_outcomes LIMIT 1$$, 'ck_cpm_target');
CREATE TEMP TABLE cpm AS SELECT id, course_outcome_id, program_outcome_id, program_specific_outcome_id FROM co_po_mappings WHERE program_outcome_id IS NOT NULL ORDER BY id LIMIT 1;
SELECT new_co_po_version(course_outcome_id, program_outcome_id, NULL, 3::smallint, 'strength raised') FROM cpm;
SELECT pg_temp.assert_true('CO-PO change creates a new version, old row kept',
  (SELECT count(*) FROM co_po_mappings m JOIN cpm USING (course_outcome_id, program_outcome_id)) = 2
  AND (SELECT strength FROM co_po_mappings m JOIN cpm USING (course_outcome_id, program_outcome_id) WHERE m.superseded_at IS NULL) = 3
  AND (SELECT strength FROM co_po_mappings m JOIN cpm USING (course_outcome_id, program_outcome_id) WHERE m.superseded_at IS NOT NULL) = (SELECT strength FROM co_po_mappings WHERE id = (SELECT id FROM cpm)));

-- calculation policy
SELECT pg_temp.expect_error('policy weights must total 100',
  $$INSERT INTO calculation_policy_versions (institution_id, version_no, version_name, formative_weight, summative_weight, effective_from)
    SELECT inst, 50, 'bad', 60, 60, DATE '2030-01-01' FROM ids$$, 'ck_policy_weights');
SELECT pg_temp.expect_error('thresholds must be ascending',
  $$INSERT INTO calculation_policy_versions (institution_id, version_no, version_name, threshold_level_1, threshold_level_2, effective_from)
    SELECT inst, 51, 'bad', 80, 60, DATE '2030-01-01' FROM ids$$, 'ck_policy_thresholds');
SELECT pg_temp.expect_error('approved policy is frozen (threshold change)',
  $$UPDATE calculation_policy_versions SET threshold_level_2 = 65 WHERE version_no = 1$$, 'frozen');
SELECT pg_temp.expect_error('approved policy cannot be deleted',
  $$DELETE FROM calculation_policy_versions WHERE version_no = 1$$, 'cannot be deleted');
SELECT pg_temp.expect_error('approving without approver',
  $$INSERT INTO calculation_policy_versions (institution_id, version_no, version_name, status, effective_from)
    SELECT inst, 52, 'x', 'APPROVED', DATE '2031-01-01' FROM ids$$, 'ck_policy_approval');
SELECT pg_temp.expect_ok('new draft version with different threshold',
  $$INSERT INTO calculation_policy_versions (institution_id, version_no, version_name, threshold_level_2, threshold_level_3, effective_from)
    SELECT inst, 2, 'v2 stricter', 65, 75, DATE '2027-08-01' FROM ids$$);
SELECT pg_temp.expect_error('two approved policies overlapping in time',
  $$UPDATE calculation_policy_versions SET status = 'APPROVED', approved_by = (SELECT hod FROM ids), approved_at = now() WHERE version_no = 2$$, 'ex_policy_no_overlap');
SELECT pg_temp.expect_ok('close v1 and approve v2 from a later date',
  $$UPDATE calculation_policy_versions SET effective_to = DATE '2027-07-31' WHERE version_no = 1;
    UPDATE calculation_policy_versions SET status = 'APPROVED', approved_by = (SELECT hod FROM ids), approved_at = now() WHERE version_no = 2$$);
SELECT pg_temp.assert_true('both policy versions kept with their own numbers',
  (SELECT count(*) FROM calculation_policy_versions WHERE threshold_level_2 = 60) = 1
  AND (SELECT count(*) FROM calculation_policy_versions WHERE threshold_level_2 = 65) = 1);

-- ===================================================================== results trace to a policy version
CREATE TEMP TABLE res AS SELECT gen_random_uuid() AS run, (SELECT id FROM calculation_policy_versions WHERE version_no = 1) AS pv;
SELECT pg_temp.expect_ok('store student CO result with policy version',
  $$INSERT INTO student_co_results (calculation_run_id, policy_version_id, student_id, course_id, course_outcome_id, academic_year_id, semester_id,
                                    earned_marks, max_marks, percentage_exact, percentage, mapped_question_count, explanation)
    SELECT run, pv, s.id, ids.course, co.id, ids.ay, ids.sem, 7.5, 12.5, 60, 60.00, 3, '{"questions":["1a","1b"]}'
      FROM res, ids, students s, course_outcomes co WHERE s.usn = 'SYN001' AND co.course_id = ids.course AND co.co_code = 'CO1'$$);
SELECT pg_temp.expect_error('result row cannot be edited',
  $$UPDATE student_co_results SET earned_marks = 12 WHERE calculation_run_id = (SELECT run FROM res)$$, 'append-only');
SELECT pg_temp.expect_error('result row needs a policy version',
  $$INSERT INTO student_co_results (calculation_run_id, student_id, course_id, course_outcome_id, academic_year_id, semester_id, earned_marks, max_marks)
    SELECT run, s.id, ids.course, co.id, ids.ay, ids.sem, 1, 2 FROM res, ids, students s, course_outcomes co WHERE s.usn='SYN002' AND co.course_id=ids.course AND co.co_code='CO1'$$, 'policy_version_id');
SELECT pg_temp.expect_error('same student, CO and run twice',
  $$INSERT INTO student_co_results (calculation_run_id, policy_version_id, student_id, course_id, course_outcome_id, academic_year_id, semester_id, earned_marks, max_marks)
    SELECT run, pv, s.id, ids.course, co.id, ids.ay, ids.sem, 1, 2 FROM res, ids, students s, course_outcomes co WHERE s.usn = 'SYN001' AND co.course_id = ids.course AND co.co_code = 'CO1'$$, 'uq_scr_run');
SELECT pg_temp.expect_error('percentage with zero denominator',
  $$INSERT INTO student_co_results (calculation_run_id, policy_version_id, student_id, course_id, course_outcome_id, academic_year_id, semester_id, earned_marks, max_marks, percentage)
    SELECT gen_random_uuid(), pv, s.id, ids.course, co.id, ids.ay, ids.sem, 0, 0, 0 FROM res, ids, students s, course_outcomes co WHERE s.usn='SYN003' AND co.course_id=ids.course AND co.co_code='CO2'$$, 'ck_scr_zero_den');
SELECT pg_temp.expect_ok('course CO attainment row',
  $$INSERT INTO course_co_attainment (calculation_run_id, policy_version_id, course_id, course_outcome_id, academic_year_id, semester_id, students_counted, students_meeting_target,
                                      formative_percent, formative_level, summative_percent, summative_level, direct_value, indirect_percent, indirect_level, final_value, calculation_trace)
    SELECT run, pv, ids.course, co.id, ids.ay, ids.sem, 12, 8, 66.67, 2, 70, 3, 2.5, 80, 3, 2.55, '{"mapping_ids":[],"policy":1}'
      FROM res, ids, course_outcomes co WHERE co.course_id = ids.course AND co.co_code = 'CO1'$$);
SELECT pg_temp.expect_error('attainment level above 3',
  $$UPDATE course_co_attainment SET formative_level = 4$$, 'append-only');
SELECT pg_temp.expect_ok('PO result (direct)',
  $$INSERT INTO po_pso_results (calculation_run_id, policy_version_id, course_id, academic_year_id, semester_id, program_outcome_id, basis, weighted_sum, max_weight, percentage, grade)
    SELECT run, pv, ids.course, ids.ay, ids.sem, po.id, 'DIRECT', 4.5, 6, 75, 2.25 FROM res, ids, program_outcomes po WHERE po.institution_id = ids.inst AND po.po_code = 'PO1'$$);
SELECT pg_temp.expect_ok('PO result (combined basis is allowed without schema change)',
  $$INSERT INTO po_pso_results (calculation_run_id, policy_version_id, course_id, academic_year_id, semester_id, program_outcome_id, basis, weighted_sum, max_weight, percentage, grade)
    SELECT run, pv, ids.course, ids.ay, ids.sem, po.id, 'COMBINED', 4.5, 6, 75, 2.25 FROM res, ids, program_outcomes po WHERE po.institution_id = ids.inst AND po.po_code = 'PO1'$$);

-- ===================================================================== snapshots, action plans
CREATE TEMP TABLE snap AS
WITH s AS (INSERT INTO report_snapshots (institution_id, course_id, academic_year_id, semester_id, policy_version_id, report_type, report_data, mappings_used, policy_used)
           SELECT inst, course, ay, sem, (SELECT pv FROM res), 'CO_ATTAINMENT_SUMMARY', '{"CO1":2.55}', '{"qcm":[],"cpm":[]}', '{"threshold":[50,60,70]}' FROM ids RETURNING id)
SELECT id FROM s;
SELECT pg_temp.expect_error('snapshot values cannot be edited',
  $$UPDATE report_snapshots SET report_data = '{"CO1":3}' WHERE id = (SELECT id FROM snap)$$, 'append-only');
SELECT pg_temp.expect_error('snapshot cannot be deleted',
  $$DELETE FROM report_snapshots WHERE id = (SELECT id FROM snap)$$, 'append-only');
SELECT pg_temp.expect_ok('snapshot workflow status can move on',
  $$UPDATE report_snapshots SET status = 'APPROVED' WHERE id = (SELECT id FROM snap)$$);
SELECT pg_temp.expect_error('same snapshot version number twice',
  $$INSERT INTO report_snapshots (institution_id, course_id, academic_year_id, semester_id, report_type, report_data)
    SELECT inst, course, ay, sem, 'CO_ATTAINMENT_SUMMARY', '{}' FROM ids$$, 'uq_report_snapshots_version');

SELECT pg_temp.expect_ok('action plan with gap',
  $$INSERT INTO action_plans (institution_id, department_id, course_id, academic_year_id, semester_id, title, target_value, attained_value, author_user_id)
    SELECT inst, dept, course, ay, sem, 'Improve CO2', 2.5, 1.9, faculty FROM ids$$);
SELECT pg_temp.assert_true('gap derived (target - attained)', (SELECT gap_value FROM action_plans WHERE title = 'Improve CO2') = 0.6);
SELECT pg_temp.expect_error('approval without reviewer',
  $$UPDATE action_plans SET status = 'APPROVED' WHERE title = 'Improve CO2'$$, 'ck_action_plans_review');
SELECT pg_temp.expect_error('AI draft without model metadata',
  $$UPDATE action_plans SET ai_generated = true WHERE title = 'Improve CO2'$$, 'ck_action_plans_ai');
SELECT pg_temp.expect_error('completed action without completion time',
  $$INSERT INTO action_plan_actions (action_plan_id, sequence_no, action_text, status) SELECT id, 1, 'x', 'COMPLETED' FROM action_plans WHERE title = 'Improve CO2'$$, 'ck_apa_completed');

-- ===================================================================== conventions hold for every table
SELECT pg_temp.assert_true('every table has id uuid PK, created_at, updated_at, updated_by',
  NOT EXISTS (
    SELECT 1 FROM information_schema.tables t
     WHERE t.table_schema = 'public' AND t.table_type = 'BASE TABLE' AND t.table_name NOT LIKE 'flyway%'
       AND (SELECT count(*) FROM information_schema.columns c
             WHERE c.table_schema = 'public' AND c.table_name = t.table_name
               AND ((c.column_name = 'id' AND c.data_type = 'uuid') OR c.column_name IN ('created_at','updated_at','updated_by'))) <> 4));
SELECT pg_temp.assert_true('every table has an updated_by foreign key and an audit-columns trigger',
  NOT EXISTS (
    SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
     WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname NOT LIKE 'flyway%'
       AND (NOT EXISTS (SELECT 1 FROM pg_constraint k WHERE k.conrelid = c.oid AND k.contype = 'f' AND k.conname = 'fk_' || c.relname || '_updated_by')
         OR NOT EXISTS (SELECT 1 FROM pg_trigger tg WHERE tg.tgrelid = c.oid AND tg.tgname = 'trg_' || c.relname || '_audit_cols'))));
SELECT pg_temp.assert_true('no floating point columns anywhere (marks are exact decimals)',
  NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND data_type IN ('real','double precision')));
SELECT pg_temp.assert_true('all 35 blueprint tables exist',
  (SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE' AND table_name IN
   ('institutions','departments','users','roles','user_role','academic_years','semesters','sections','courses','course_faculty','course_outcomes',
    'program_outcomes','program_specific_outcomes','students','enrollments','assessments','assessment_questions','question_choice_groups',
    'question_co_mapping','student_marks','attendance','assessment_config','calculation_policy_versions','student_co_results','course_co_attainment',
    'survey_templates','survey_questions','survey_responses','co_po_mappings','po_pso_results','action_plans','action_plan_actions','report_snapshots',
    'import_jobs','audit_logs')) = 35);
SELECT pg_temp.assert_true('foreign keys exist everywhere a *_id column points elsewhere',
  NOT EXISTS (
    SELECT 1 FROM information_schema.columns c
     WHERE c.table_schema = 'public' AND c.column_name LIKE '%\_id' ESCAPE '\' AND c.column_name NOT IN ('calculation_run_id','submission_id','request_id')   -- opaque grouping ids
       AND NOT (c.table_name = 'audit_logs' AND c.column_name = 'entity_id')              -- polymorphic reference
       AND c.table_name IN (SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE')
       AND c.table_name NOT LIKE 'flyway%'
       AND NOT EXISTS (SELECT 1 FROM pg_constraint k JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = ANY (k.conkey)
                        WHERE k.contype = 'f' AND k.conrelid = format('public.%I', c.table_name)::regclass AND a.attname = c.column_name)));

ROLLBACK;
\echo ALL TESTS PASSED
