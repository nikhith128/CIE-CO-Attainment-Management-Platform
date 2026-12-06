-- Reference dataset for development and QA parity tests. 100% SYNTHETIC: no real students, no real USNs.
-- Never load into production. It exercises the three CIE templates, choice groups, absent/withheld
-- marks, attendance, mappings, an approved policy and two result runs.
-- The real workbook (1BCS302-OOPJ.xlsx) is to be loaded over this structure by the database team together
-- with QA; this file proves the shape and gives the backend something to call.
-- Run after V1..V10:  psql -f db/seed/reference_dataset.sql

BEGIN;
SET LOCAL app.user_id = '';

INSERT INTO institutions (id, name, code, address)
VALUES ('00000000-0000-4000-8000-000000000001', 'Demo Institute of Technology', 'DEMO001', 'Synthetic address');
SELECT seed_institution_defaults('00000000-0000-4000-8000-000000000001');

INSERT INTO departments (id, institution_id, name, code)
VALUES ('00000000-0000-4000-8000-000000000010', '00000000-0000-4000-8000-000000000001', 'Computer Science and Engineering', 'CSE');

INSERT INTO users (id, institution_id, department_id, full_name, email, status) VALUES
 ('00000000-0000-4000-8000-000000000101', '00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000010', 'Demo Admin',   'admin@demo.test',   'ACTIVE'),
 ('00000000-0000-4000-8000-000000000102', '00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000010', 'Demo Faculty', 'faculty@demo.test', 'ACTIVE'),
 ('00000000-0000-4000-8000-000000000103', '00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000010', 'Demo HOD',     'hod@demo.test',     'ACTIVE');

INSERT INTO user_role (user_id, role_id, scope_type)
SELECT '00000000-0000-4000-8000-000000000101', id, 'GLOBAL' FROM roles WHERE name = 'SYSTEM_ADMIN';
INSERT INTO user_role (user_id, role_id, scope_type, department_id)
SELECT '00000000-0000-4000-8000-000000000103', id, 'DEPARTMENT', '00000000-0000-4000-8000-000000000010' FROM roles WHERE name = 'HOD_REVIEWER';

INSERT INTO academic_years (id, institution_id, year_name, start_date, end_date, status)
VALUES ('00000000-0000-4000-8000-000000000020', '00000000-0000-4000-8000-000000000001', '2025-26', '2025-08-01', '2026-07-31', 'ACTIVE');
INSERT INTO semesters (id, academic_year_id, semester_number, start_date, end_date)
VALUES ('00000000-0000-4000-8000-000000000030', '00000000-0000-4000-8000-000000000020', 3, '2025-08-01', '2025-12-31');
INSERT INTO sections (id, department_id, academic_year_id, semester_id, section_name)
VALUES ('00000000-0000-4000-8000-000000000040', '00000000-0000-4000-8000-000000000010', '00000000-0000-4000-8000-000000000020', '00000000-0000-4000-8000-000000000030', 'A');

INSERT INTO courses (id, department_id, course_code, course_name, credits, course_type, expected_co_count)
VALUES ('00000000-0000-4000-8000-000000000050', '00000000-0000-4000-8000-000000000010', '1BCS302', 'Object Oriented Programming with Java (sample)', 3, 'THEORY', 6);
INSERT INTO course_faculty (course_id, faculty_user_id, academic_year_id, semester_id, section_id)
VALUES ('00000000-0000-4000-8000-000000000050', '00000000-0000-4000-8000-000000000102', '00000000-0000-4000-8000-000000000020', '00000000-0000-4000-8000-000000000030', '00000000-0000-4000-8000-000000000040');

INSERT INTO course_outcomes (course_id, co_number, co_code, statement, target_value)
SELECT '00000000-0000-4000-8000-000000000050', n, 'CO' || n, 'Sample course outcome ' || n, NULL FROM generate_series(1, 6) n;

INSERT INTO program_specific_outcomes (department_id, pso_code, title)
SELECT '00000000-0000-4000-8000-000000000010', 'PSO' || n, 'Sample PSO ' || n FROM generate_series(1, 3) n;

-- 12 synthetic students: SYN001 ... SYN012
INSERT INTO students (id, institution_id, department_id, usn, full_name, admission_year, current_semester_id)
SELECT ('00000000-0000-4000-8000-0000000002' || lpad(n::text, 2, '0'))::uuid,
       '00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000010',
       'SYN' || lpad(n::text, 3, '0'), 'Synthetic Student ' || n, 2024, '00000000-0000-4000-8000-000000000030'
  FROM generate_series(1, 12) n;
INSERT INTO enrollments (student_id, course_id, academic_year_id, semester_id, section_id, enrollment_date)
SELECT id, '00000000-0000-4000-8000-000000000050', '00000000-0000-4000-8000-000000000020', '00000000-0000-4000-8000-000000000030',
       '00000000-0000-4000-8000-000000000040', DATE '2025-08-05'
  FROM students WHERE institution_id = '00000000-0000-4000-8000-000000000001';

-- three CIE assessments, built from the institution's template versions
SELECT build_assessment_from_config(c.id, '00000000-0000-4000-8000-000000000050', '00000000-0000-4000-8000-000000000020',
                                    '00000000-0000-4000-8000-000000000030',
                                    replace(c.assessment_type, '_', '-'), DATE '2025-09-15', '00000000-0000-4000-8000-000000000040')
  FROM assessment_config c
 WHERE c.institution_id = '00000000-0000-4000-8000-000000000001' AND c.assessment_type IN ('CIE_I', 'CIE_II', 'CIE_III')
 ORDER BY c.assessment_type;

-- deterministic synthetic marks in half-mark steps; student 11 is absent in CIE-II, student 12 withheld in CIE-III
INSERT INTO student_marks (student_id, assessment_id, question_id, obtained_marks, max_marks, mark_status, entry_source)
SELECT s.id, q.assessment_id, q.id,
       CASE WHEN (a.assessment_type = 'CIE_II'  AND s.usn = 'SYN011') OR (a.assessment_type = 'CIE_III' AND s.usn = 'SYN012') THEN NULL
            ELSE floor(q.max_marks * (abs(hashtext(s.usn || q.question_label || a.assessment_type)) % 101) / 100.0 * 2) / 2 END,
       q.max_marks,
       CASE WHEN a.assessment_type = 'CIE_II'  AND s.usn = 'SYN011' THEN 'ABSENT'
            WHEN a.assessment_type = 'CIE_III' AND s.usn = 'SYN012' THEN 'WITHHELD'
            ELSE 'ENTERED' END,
       'SYSTEM'
  FROM students s
  JOIN assessments a ON a.course_id = '00000000-0000-4000-8000-000000000050'
  JOIN assessment_questions q ON q.assessment_id = a.id
 WHERE s.institution_id = '00000000-0000-4000-8000-000000000001';

INSERT INTO attendance (student_id, course_id, academic_year_id, semester_id, assessment_id, attended_classes, conducted_classes)
SELECT s.id, '00000000-0000-4000-8000-000000000050', '00000000-0000-4000-8000-000000000020', '00000000-0000-4000-8000-000000000030',
       a.id, 18 + (abs(hashtext(s.usn)) % 8), 25
  FROM students s JOIN assessments a ON a.course_id = '00000000-0000-4000-8000-000000000050'
 WHERE s.institution_id = '00000000-0000-4000-8000-000000000001';

-- question -> CO mapping (each main question maps to one CO, CO1..CO4) and CO -> PO/PSO mapping
INSERT INTO question_co_mapping (question_id, course_outcome_id)
SELECT q.id, co.id
  FROM assessment_questions q
  JOIN assessments a ON a.id = q.assessment_id AND a.course_id = '00000000-0000-4000-8000-000000000050'
  JOIN course_outcomes co ON co.course_id = a.course_id AND co.co_number = ((q.main_question_no - 1) % 4) + 1;

INSERT INTO co_po_mappings (course_outcome_id, program_outcome_id, strength)
SELECT co.id, po.id, 1 + ((co.co_number + substring(po.po_code from 3)::int) % 3)
  FROM course_outcomes co
  JOIN program_outcomes po ON po.institution_id = '00000000-0000-4000-8000-000000000001' AND substring(po.po_code from 3)::int <= 6
 WHERE co.course_id = '00000000-0000-4000-8000-000000000050';
INSERT INTO co_po_mappings (course_outcome_id, program_specific_outcome_id, strength)
SELECT co.id, pso.id, 2
  FROM course_outcomes co
  JOIN program_specific_outcomes pso ON pso.department_id = '00000000-0000-4000-8000-000000000010' AND pso.pso_code = 'PSO1'
 WHERE co.course_id = '00000000-0000-4000-8000-000000000050';

-- approve the default policy so results can reference it
UPDATE calculation_policy_versions
   SET status = 'APPROVED', approved_by = '00000000-0000-4000-8000-000000000103', approved_at = now()
 WHERE institution_id = '00000000-0000-4000-8000-000000000001' AND version_no = 1;

COMMIT;
