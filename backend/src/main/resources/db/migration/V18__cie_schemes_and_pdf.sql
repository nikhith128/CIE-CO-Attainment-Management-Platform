-- V18: [PROVISIONAL] Configurable course assessment schemes (Theory / Integrated / extensible types),
-- persisted student CIE rollup results, and PDF export support (PDFBox).

CREATE TABLE course_assessment_schemes (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid REFERENCES institutions (id),     -- NULL = system [PROVISIONAL] default template
    course_id       uuid REFERENCES courses (id),          -- NULL = reusable across all courses of course_type
    course_type     text NOT NULL,                         -- e.g. THEORY, INTEGRATED, LAB_ONLY, or custom
    scheme_name     text NOT NULL,
    max_total_marks numeric(8,2) NOT NULL,
    min_total_marks numeric(8,2),
    components      jsonb NOT NULL DEFAULT '[]'::jsonb,    -- declarative component rules (no code change per type)
    is_active       boolean NOT NULL DEFAULT true,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    updated_by      uuid,
    deleted_at      timestamptz,
    CONSTRAINT ck_cas_course_type CHECK (course_type <> ''),
    CONSTRAINT ck_cas_max_total   CHECK (max_total_marks > 0),
    CONSTRAINT ck_cas_min_total   CHECK (min_total_marks IS NULL OR (min_total_marks >= 0 AND min_total_marks <= max_total_marks)),
    CONSTRAINT ck_cas_components  CHECK (jsonb_typeof(components) = 'array')
);
CREATE UNIQUE INDEX uq_cas_active_scope ON course_assessment_schemes
    (institution_id, course_id, course_type) NULLS NOT DISTINCT
    WHERE is_active = true AND deleted_at IS NULL;
CREATE INDEX ix_cas_institution ON course_assessment_schemes (institution_id, course_type) WHERE deleted_at IS NULL;
CREATE INDEX ix_cas_course      ON course_assessment_schemes (course_id) WHERE course_id IS NOT NULL AND deleted_at IS NULL;
SELECT register_table('course_assessment_schemes');

-- Seed [PROVISIONAL] default schemes for THEORY and INTEGRATED (new types can be inserted without code edits).
INSERT INTO course_assessment_schemes (
    id, institution_id, course_id, course_type, scheme_name, max_total_marks, min_total_marks, components, is_active
) VALUES
(
    '00000000-0000-4000-8000-000000000101'::uuid,
    NULL, NULL, 'THEORY',
    '[PROVISIONAL] Theory CIE Scheme (Tests Avg 25 + A1 10 + A2 10 + A3 5 = 50)',
    50.00, NULL,
    $j$[
      {
        "code": "TESTS_AVG",
        "label": "CIE Test 1 & Test 2 Average",
        "kind": "AVERAGE",
        "assessmentTypes": ["CIE_I", "CIE_II"],
        "maxMarks": 25.00,
        "scale": 0,
        "roundingMode": "HALF_UP",
        "improvementReplacements": [
          {"sourceType": "IMPROVEMENT", "targetType": "CIE_I", "mode": "MAX_IF_HIGHER"}
        ]
      },
      {
        "code": "ASSIGNMENT_1",
        "label": "Assignment 1",
        "kind": "COMPONENT",
        "assessmentType": "ASSIGNMENT",
        "componentLabel": "A1",
        "maxMarks": 10.00
      },
      {
        "code": "ASSIGNMENT_2",
        "label": "Assignment 2",
        "kind": "COMPONENT",
        "assessmentType": "ASSIGNMENT",
        "componentLabel": "A2",
        "maxMarks": 10.00
      },
      {
        "code": "ASSIGNMENT_3",
        "label": "Assignment 3",
        "kind": "COMPONENT",
        "assessmentType": "ASSIGNMENT",
        "componentLabel": "A3",
        "maxMarks": 5.00
      }
    ]$j$::jsonb,
    true
),
(
    '00000000-0000-4000-8000-000000000102'::uuid,
    NULL, NULL, 'INTEGRATED',
    '[PROVISIONAL] Integrated CIE Scheme (Tests Avg 25 [min 10] + Lab 25 [min 10] = 50)',
    50.00, 20.00,
    $j$[
      {
        "code": "TESTS_AVG",
        "label": "CIE Test 1 & Test 2 Average (Theory)",
        "kind": "AVERAGE",
        "assessmentTypes": ["CIE_I", "CIE_II"],
        "maxMarks": 25.00,
        "minPassMarks": 10.00,
        "scale": 0,
        "roundingMode": "HALF_UP",
        "improvementReplacements": [
          {"sourceType": "IMPROVEMENT", "targetType": "CIE_I", "mode": "MAX_IF_HIGHER"}
        ]
      },
      {
        "code": "LAB",
        "label": "Lab Component",
        "kind": "COMPONENT",
        "assessmentType": "LAB",
        "maxMarks": 25.00,
        "minPassMarks": 10.00
      }
    ]$j$::jsonb,
    true
)
ON CONFLICT DO NOTHING;

CREATE TABLE student_cie_results (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    calculation_run_id  uuid NOT NULL REFERENCES calculation_runs (id) ON DELETE RESTRICT,
    policy_version_id   uuid NOT NULL REFERENCES calculation_policy_versions (id),
    scheme_id           uuid REFERENCES course_assessment_schemes (id),
    student_id          uuid NOT NULL REFERENCES students (id),
    course_id           uuid NOT NULL REFERENCES courses (id),
    academic_year_id    uuid NOT NULL REFERENCES academic_years (id),
    semester_id         uuid NOT NULL REFERENCES semesters (id),
    course_type         text NOT NULL,
    total_cie_marks     numeric(8,2),
    max_cie_marks       numeric(8,2) NOT NULL,
    meets_minimums      boolean NOT NULL DEFAULT true,
    component_breakdown jsonb NOT NULL DEFAULT '{}'::jsonb,
    calculated_at       timestamptz NOT NULL DEFAULT now(),
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    updated_by          uuid,
    CONSTRAINT ck_scie_marks CHECK (total_cie_marks IS NULL OR (total_cie_marks >= 0 AND total_cie_marks <= max_cie_marks)),
    CONSTRAINT ck_scie_max   CHECK (max_cie_marks > 0)
);
CREATE UNIQUE INDEX uq_scie_run ON student_cie_results (calculation_run_id, student_id);
CREATE INDEX ix_scie_course ON student_cie_results (course_id, academic_year_id, semester_id, calculated_at DESC);
CREATE INDEX ix_scie_student ON student_cie_results (student_id, course_id);
SELECT register_table('student_cie_results');
SELECT make_append_only('student_cie_results');

-- Allow PDF exports in export_jobs (PDFBox selected under BD-06 [PROVISIONAL]).
ALTER TABLE export_jobs DROP CONSTRAINT ck_export_jobs_format;
ALTER TABLE export_jobs ADD CONSTRAINT ck_export_jobs_format CHECK (format IN ('XLSX', 'CSV', 'PDF'));

-- [PROVISIONAL] Default absent rule for new policies: absent counts as 0 (exempt/withheld excluded).
ALTER TABLE calculation_policy_versions ALTER COLUMN absent_mark_rule SET DEFAULT 'COUNT_AS_ZERO';
