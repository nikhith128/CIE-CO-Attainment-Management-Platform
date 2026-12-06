-- Index check: loading the full marks grid for one course must use the grid index, not a table scan.
-- Run on a scratch database that has the reference dataset. Adds 1,500 synthetic students first (200 in the course under test, 600 in each of 25 other courses).
INSERT INTO students (institution_id, department_id, usn, full_name)
SELECT '00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000010', 'PERF' || lpad(n::text, 5, '0'), 'Perf ' || n
  FROM generate_series(1, 1500) n;
INSERT INTO student_marks (student_id, assessment_id, question_id, obtained_marks, max_marks, entry_source)
SELECT s.id, q.assessment_id, q.id, floor(q.max_marks * (abs(hashtext(s.usn || q.question_label)) % 101) / 100.0 * 2) / 2, q.max_marks, 'SYSTEM'
  FROM (SELECT * FROM students WHERE usn LIKE 'PERF%' ORDER BY usn LIMIT 200) s      -- the course under test: 200 students
  CROSS JOIN assessment_questions q
  JOIN assessments a ON a.id = q.assessment_id AND a.course_id = '00000000-0000-4000-8000-000000000050';
-- 25 other courses, each with a CIE-I of 600 students, so one course is a small slice of the table
INSERT INTO courses (department_id, course_code, course_name)
SELECT '00000000-0000-4000-8000-000000000010', 'C' || n, 'Filler ' || n FROM generate_series(1, 25) n;
SELECT build_assessment_from_config(
         (SELECT id FROM assessment_config WHERE institution_id = '00000000-0000-4000-8000-000000000001' AND assessment_type = 'CIE_I'),
         c.id, '00000000-0000-4000-8000-000000000020', '00000000-0000-4000-8000-000000000030', 'CIE-I')
  FROM courses c WHERE c.course_code LIKE 'C%' AND c.course_code <> '1BCS302' AND c.course_code ~ '^C[0-9]+$';
INSERT INTO student_marks (student_id, assessment_id, question_id, obtained_marks, max_marks, entry_source)
SELECT s.id, q.assessment_id, q.id, floor(q.max_marks * (abs(hashtext(s.usn || q.id::text)) % 101) / 100.0 * 2) / 2, q.max_marks, 'SYSTEM'
  FROM (SELECT * FROM students WHERE usn LIKE 'PERF%' ORDER BY usn LIMIT 600) s
  CROSS JOIN assessment_questions q JOIN assessments a ON a.id = q.assessment_id
 WHERE a.course_id IN (SELECT id FROM courses WHERE course_code ~ '^C[0-9]+$');
VACUUM (ANALYZE);   -- sets the visibility map so index-only scans are possible, like a normal autovacuumed system
\echo '--- marks grid for one course (expect Index Only Scan / Index Scan on ix_student_marks_grid)'
EXPLAIN (ANALYZE, COSTS OFF, TIMING OFF, SUMMARY ON)
SELECT m.student_id, m.question_id, m.obtained_marks, m.mark_status
  FROM assessments a
  JOIN student_marks m ON m.assessment_id = a.id AND m.deleted_at IS NULL
 WHERE a.course_id = '00000000-0000-4000-8000-000000000050' AND a.deleted_at IS NULL
   AND a.academic_year_id = '00000000-0000-4000-8000-000000000020' AND a.semester_id = '00000000-0000-4000-8000-000000000030';
\echo '--- one assessment, one page of 50 students (pagination)'
EXPLAIN (ANALYZE, COSTS OFF, TIMING OFF, SUMMARY ON)
SELECT m.student_id, m.question_id, m.obtained_marks FROM student_marks m
 WHERE m.assessment_id = (SELECT id FROM assessments WHERE assessment_name = 'CIE-I' AND course_id = '00000000-0000-4000-8000-000000000050') AND m.deleted_at IS NULL
   AND m.student_id > '00000000-0000-4000-8000-000000000000' ORDER BY m.student_id, m.question_id LIMIT 600;
