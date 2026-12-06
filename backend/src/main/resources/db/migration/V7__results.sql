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
