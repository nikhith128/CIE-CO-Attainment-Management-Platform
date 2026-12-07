# 09 — Database Schema

> **Document ID:** DOC-09
> **Status:** Baseline v1.0 — 2026-12-06. **All structures are PROPOSED** until migrations are reviewed and approved.
> **Sources:** Official specification §8 (core table list), §11–§17 (formula inputs), §20–§21; backend modules in `08`.
> **Related:** [08 Backend](08-BACKEND-ARCHITECTURE.md) · [10 API](10-API-DOCUMENTATION.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)

---

## 1. Conventions

| Rule | Decision |
|---|---|
| Database | PostgreSQL 16+ `[PROPOSED]` |
| Primary keys | UUID, default `gen_random_uuid()` |
| Table naming | plural `snake_case` |
| Column naming | `snake_case` |
| Timestamps | `timestamptz`, stored UTC |
| Exact numbers | `numeric`, never floating point |
| Marks | `numeric(10,2)` |
| Percentages | `numeric(7,2)` (0–100 with 2 decimals; wider than 100 allowed only if a formula can exceed it) |
| Levels | `smallint` constrained 0–3 |
| Status enums | `varchar` + `CHECK` constraint (easier to evolve than native enums) |
| JSON | `jsonb`, only for traces, snapshots, previews, and policy payloads |
| Soft delete | Not used by default; use `status` and FK `RESTRICT`. Exceptions documented per table. |
| Audit columns | `created_at`, `created_by`, `updated_at`, `updated_by` where mutable |
| Optimistic locking | `version integer NOT NULL DEFAULT 1` on marks, mappings, config, and mutable aggregates |
| Tenant key | `institution_id` on institution-owned records for scope filtering |
| Timezone | UTC in DB; institution timezone for rendering |

**Referential actions**

- `ON DELETE RESTRICT` for academic history (users, courses, students, results).
- `ON DELETE CASCADE` only for owned children where history is meaningless without the parent (e.g., `survey_answers` → `survey_responses`), and never for audit/results.
- Deactivation is preferred over deletion.

**Numeric precision**

- Intermediate calculation may use higher scale; **stored** results follow the documented rounding.
- Do not store a rounded value and a raw value in the same column; store the result and its trace.

---

## 2. Enumerated Values (Proposed)

| Domain | Values |
|---|---|
| User status | `ACTIVE`, `INACTIVE`, `LOCKED` |
| Role code | `SYSTEM_ADMIN`, `HOD_REVIEWER`, `COURSE_FACULTY`, `STUDENT` |
| Scope type | `INSTITUTION`, `DEPARTMENT`, `COURSE`, `SELF` |
| Course status | `DRAFT`, `ACTIVE`, `LOCKED`, `ARCHIVED` |
| Assessment type | `CIE_I`, `CIE_II`, `CIE_III`, `FORMATIVE`, `SUMMATIVE`, `ASSIGNMENT`, `CUSTOM` |
| Assessment status | `DRAFT`, `PUBLISHED`, `LOCKED`, `CALCULATED`, `SUBMITTED`, `APPROVED`, `RETURNED`, `ARCHIVED` |
| Choice rule | `BEST_OF`, `MANDATORY`, `ALL`, `CUSTOM` |
| Mark status | `NOT_ENTERED`, `ENTERED`, `ABSENT`, `WITHHELD`, `EXEMPT` |
| Mark source | `MANUAL`, `IMPORT` |
| Calculation run status | `QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED`, `STALE`, `SUPERSEDED` |
| Policy status | `DRAFT`, `ACTIVE`, `RETIRED` |
| Attainment mode | `DIRECT`, `INDIRECT` |
| Outcome type | `PO`, `PSO` |
| Survey status | `DRAFT`, `PUBLISHED`, `CLOSED`, `ARCHIVED` |
| Survey question type | `RATING`, `TEXT` |
| Action plan status | `DRAFT`, `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, `RETURNED`, `CLOSED` |
| Action status | `OPEN`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| Job status | `QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` |
| Report scope | `COURSE`, `ASSESSMENT`, `STUDENT` |
| Import type | `ROSTER`, `MARKS`, `CO_MAPPING`, `PO_MAPPING`, `LEGACY_WORKBOOK` |
| Gap unit | `PERCENT`, `LEVEL`, `MARKS` |

> Every status value must also exist in the application's enum and API contract. Adding a value requires a migration + contract update.

---

## 3. Entity Catalogue

The specification's core table list is the baseline (spec §8). Tables marked **[+]** are supplemental structures required to implement the documented behaviour; they are proposals, not new academic rules.

| # | Table | Purpose | Source |
|---|---|---|---|
| 1 | `institutions` | Institution identity/settings | Spec |
| 2 | `departments` | Academic departments | Spec |
| 3 | `branches` | Optional organizational level | [+] Pending OQ-10 |
| 4 | `academic_years` | Academic years | Spec |
| 5 | `semesters` | Semesters in a year | Spec |
| 6 | `sections` | Class sections | Spec |
| 7 | `users` | Login identities | Spec |
| 8 | `roles` | Role catalogue | Spec |
| 9 | `user_roles` | Role + scope assignments | Spec |
| 10 | `students` | Student master | Spec |
| 11 | `courses` | Course offering | Spec |
| 12 | `course_faculty` | Faculty assignment | Spec |
| 13 | `course_outcomes` | CO definitions | Spec |
| 14 | `program_outcomes` | PO definitions | Spec |
| 15 | `program_specific_outcomes` | PSO definitions | Spec |
| 16 | `enrollments` | Student↔course | Spec |
| 17 | `assessment_templates` | Reusable structures | [+] |
| 18 | `assessments` | Assessment instances | Spec |
| 19 | `assessment_questions` | Questions/sub-questions | Spec |
| 20 | `question_choice_groups` | Choice/best-of groups | Spec |
| 21 | `question_choice_members` | Question→group membership | [+] |
| 22 | `question_co_mapping` | Question→CO | Spec |
| 23 | `student_marks` | Question-level marks | Spec |
| 24 | `attendance` | Conducted/attended | Spec |
| 25 | `assessment_config` | Course/institution assessment defaults | Spec |
| 26 | `calculation_policy_versions` | Versioned thresholds/weights | Spec |
| 27 | `calculation_runs` | Immutable calculation executions | [+] |
| 28 | `student_co_results` | Student CO earned/max/% | Spec |
| 29 | `course_co_attainment` | CO formative/summative/direct/indirect/final | Spec |
| 30 | `co_po_mappings` | CO→PO/PSO strength | Spec |
| 31 | `po_pso_results` | PO/PSO direct/indirect results | Spec |
| 32 | `survey_templates` | CES surveys | Spec |
| 33 | `survey_questions` | Survey questions | Spec |
| 34 | `survey_rating_options` | Rating labels 0–4 | [+] |
| 35 | `survey_responses` | Survey submissions | Spec |
| 36 | `survey_answers` | Per-question ratings | [+] |
| 37 | `action_plans` | Course action plan | Spec |
| 38 | `action_plan_actions` | Observations/actions | Spec |
| 39 | `report_snapshots` | Immutable report payloads | Spec |
| 40 | `export_jobs` | Report export jobs | [+] |
| 41 | `import_jobs` | Import jobs/previews | Spec |
| 42 | `audit_logs` | Audit trail | Spec |
| 43 | `notifications` | In-app notifications | [+] |

---

## 4. Institution and Academic Structure

### 4.1 `institutions`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK, default `gen_random_uuid()` |
| `name` | varchar(200) | no | — |
| `code` | varchar(50) | no | UNIQUE |
| `address` | text | yes | — |
| `contact_email` | varchar(254) | yes | format checked in app |
| `contact_phone` | varchar(30) | yes | — |
| `logo_ref` | varchar(500) | yes | object storage reference |
| `timezone` | varchar(64) | no | IANA timezone, default `Asia/Kolkata` only if approved |
| `locale` | varchar(20) | no | default `en-IN` only if approved |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |
| `created_at` | timestamptz | no | default `now()` |
| `updated_at` | timestamptz | no | default `now()` |

**Indexes:** `uq_institutions_code (code)`.

### 4.2 `departments`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` RESTRICT |
| `name` | varchar(200) | no | — |
| `code` | varchar(50) | no | — |
| `hod_user_id` | uuid | yes | FK → `users(id)` SET NULL (informational; access comes from roles) |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_departments_code (institution_id, code)`, `ix_departments_institution (institution_id)`, `ix_departments_hod (hod_user_id)`.

### 4.3 `branches` — `[PENDING OQ-10]`

> Not part of the confirmed specification. Two possible models exist: (a) branch is synonymous with department, or (b) branch is a sub-unit of a department. The columns below assume **(b)** and must not be implemented until approved.

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `department_id` | uuid | yes | FK → `departments(id)` (nullable if branch is top-level) |
| `name` | varchar(200) | no | — |
| `code` | varchar(50) | no | — |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_branches_code (institution_id, code)`, `ix_branches_department (department_id)`.

### 4.4 `academic_years`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `label` | varchar(50) | no | e.g., `2026-27` |
| `start_date` | date | no | — |
| `end_date` | date | no | CHECK end > start |
| `is_active` | boolean | no | default false |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_academic_years_label (institution_id, label)`, `ix_academic_years_active (institution_id, is_active)`.
**Constraint:** partial unique index `uq_one_active_year ON academic_years(institution_id) WHERE is_active`.

### 4.5 `semesters`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `academic_year_id` | uuid | no | FK → `academic_years(id)` |
| `number` | smallint | no | CHECK 1–12 (institution range) |
| `label` | varchar(80) | no | e.g., `Semester 5` |
| `start_date` | date | yes | — |
| `end_date` | date | yes | CHECK end > start when both present |
| `is_active` | boolean | no | default false |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_semesters_number (academic_year_id, number)`, `ix_semesters_year (academic_year_id)`.

### 4.6 `sections`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `department_id` | uuid | no | FK → `departments(id)` |
| `name` | varchar(80) | no | e.g., `A` |
| `code` | varchar(50) | no | e.g., `5A` |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_sections_code (department_id, code)`, `ix_sections_institution (institution_id)`.

---

## 5. Identity, Roles, Students

### 5.1 `users`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `email` | varchar(254) | no | — |
| `full_name` | varchar(200) | no | — |
| `employee_code` | varchar(50) | yes | — |
| `password_hash` | varchar(255) | yes | null when SSO-only |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE`, `LOCKED` |
| `mfa_enabled` | boolean | no | default false |
| `last_login_at` | timestamptz | yes | — |
| `created_at` / `updated_at` | timestamptz | no | — |
| `created_by` / `updated_by` | uuid | yes | FK → `users(id)` |

**Indexes:** `uq_users_email (institution_id, lower(email))`, `ix_users_status (institution_id, status)`, `ix_users_department` (via assignment if added).
**Notes:** email uniqueness per institution; confirm OQ-16 if USN/identity uniqueness is institution-wide.

### 5.2 `roles`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `code` | varchar(50) | no | UNIQUE (`SYSTEM_ADMIN`, …) |
| `name` | varchar(100) | no | — |
| `description` | text | yes | — |
| `is_system` | boolean | no | default true; system roles cannot be deleted |
| `created_at` | timestamptz | no | — |

**Seed:** the four confirmed roles.

### 5.3 `user_roles`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `user_id` | uuid | no | FK → `users(id)` CASCADE |
| `role_id` | uuid | no | FK → `roles(id)` RESTRICT |
| `scope_type` | varchar(20) | no | `INSTITUTION`, `DEPARTMENT`, `COURSE`, `SELF` |
| `scope_id` | uuid | no | ID of institution/department/course/self record |
| `granted_by` | uuid | yes | FK → `users(id)` |
| `granted_at` | timestamptz | no | default `now()` |

**Indexes:** `uq_user_roles (user_id, role_id, scope_type, scope_id)`, `ix_user_roles_scope (scope_type, scope_id)`, `ix_user_roles_user (user_id)`.
**Rule:** a `COURSE_FACULTY` grant must also have a matching `course_faculty` row; see §6.2. Enforce in the service layer and a consistency test.

### 5.4 `students`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `department_id` | uuid | no | FK → `departments(id)` |
| `usn` | varchar(40) | no | normalized uppercase/trim |
| `full_name` | varchar(200) | no | — |
| `programme` | varchar(120) | yes | — |
| `email` | varchar(254) | yes | — |
| `user_id` | uuid | yes | FK → `users(id)` SET NULL (optional student login) |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_students_usn (institution_id, usn)`, `ix_students_department (department_id)`, `ix_students_name (institution_id, full_name)`, `ix_students_user (user_id)`.
**Uniqueness:** institution-wide by default; change to `(institution_id, programme, usn)` only if OQ-16 requires it.

---

## 6. Courses, Outcomes, Enrolment

### 6.1 `courses`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `department_id` | uuid | no | FK → `departments(id)` |
| `academic_year_id` | uuid | no | FK → `academic_years(id)` |
| `semester_id` | uuid | no | FK → `semesters(id)` |
| `section_id` | uuid | no | FK → `sections(id)` |
| `code` | varchar(30) | no | e.g., `1BCS302` |
| `title` | varchar(200) | no | — |
| `credits` | numeric(4,1) | yes | CHECK > 0 if present |
| `co_count` | smallint | no | default 6? **Do not seed a value; require explicit configuration.** |
| `status` | varchar(20) | no | `DRAFT`, `ACTIVE`, `LOCKED`, `ARCHIVED` |
| `created_by` / `updated_by` | uuid | yes | FK → `users(id)` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_courses_offering (institution_id, code, academic_year_id, semester_id, section_id)`, `ix_courses_term (academic_year_id, semester_id)`, `ix_courses_department (department_id)`.
**Notes:** `co_count` should be derived from `course_outcomes` or set explicitly at creation; do not assume 6.

### 6.2 `course_faculty`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` CASCADE |
| `user_id` | uuid | no | FK → `users(id)` RESTRICT |
| `role_in_course` | varchar(20) | no | `PRIMARY`, `CO_FACULTY` |
| `assigned_by` | uuid | yes | FK → `users(id)` |
| `assigned_at` | timestamptz | no | default `now()` |

**Indexes:** `uq_course_faculty (course_id, user_id)`, `ix_course_faculty_user (user_id)`, partial unique `uq_course_primary ON course_faculty(course_id) WHERE role_in_course='PRIMARY'` if exactly one primary is required; otherwise enforce "at least one" in service.

### 6.3 `course_outcomes`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` CASCADE |
| `code` | varchar(20) | no | `CO1`… |
| `description` | text | no | — |
| `display_order` | smallint | no | — |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_course_outcomes_code (course_id, code)`, `ix_course_outcomes_course (course_id, display_order)`.

### 6.4 `program_outcomes`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `code` | varchar(20) | no | `PO1`…`PO12` observed |
| `description` | text | no | — |
| `display_order` | smallint | no | — |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |

**Indexes:** `uq_program_outcomes_code (institution_id, code)`.

### 6.5 `program_specific_outcomes`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `department_id` | uuid | yes | FK → `departments(id)` (null = institution-wide) |
| `code` | varchar(20) | no | `PSO1`… |
| `description` | text | no | — |
| `display_order` | smallint | no | — |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |

**Indexes:** `uq_pso_code (institution_id, department_id, code)` (use `NULLS NOT DISTINCT` or a partial index for institution-wide rows).

### 6.6 `enrollments`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` |
| `student_id` | uuid | no | FK → `students(id)` |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE`, `UNENROLLED` |
| `enrolled_at` | timestamptz | no | default `now()` |
| `enrolled_by` | uuid | yes | FK → `users(id)` |

**Indexes:** `uq_enrollments (course_id, student_id)`, `ix_enrollments_student (student_id)`, `ix_enrollments_status (course_id, status)`.

---

## 7. Assessment Structure

### 7.1 `assessment_templates` **[+]**

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `name` | varchar(150) | no | — |
| `type` | varchar(20) | no | assessment type |
| `version` | integer | no | default 1 |
| `structure_json` | jsonb | no | questions/groups/maxima definition |
| `status` | varchar(20) | no | `DRAFT`, `ACTIVE`, `ARCHIVED` |
| `created_by` / `created_at` | uuid / timestamptz | no | — |

**Indexes:** `uq_assessment_templates (institution_id, name, version)`.

### 7.2 `assessments`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` |
| `type` | varchar(20) | no | `CIE_I`, `CIE_II`, `CIE_III`, … |
| `name` | varchar(150) | no | — |
| `assessment_date` | date | yes | — |
| `max_marks` | numeric(10,2) | no | CHECK > 0 |
| `weight` | numeric(5,2) | yes | CHECK 0–100 |
| `category` | varchar(50) | yes | e.g., `CIE`, `ASSIGNMENT` |
| `status` | varchar(20) | no | lifecycle enum |
| `template_id` | uuid | yes | FK → `assessment_templates(id)` SET NULL |
| `choice_rule` | varchar(20) | yes | assessment-level default rule |
| `attendance_enabled` | boolean | no | default false |
| `published_at` | timestamptz | yes | — |
| `locked_at` | timestamptz | yes | — |
| `submitted_at` | timestamptz | yes | — |
| `created_by` / `updated_by` | uuid | yes | FK → `users(id)` |
| `created_at` / `updated_at` | timestamptz | no | — |
| `version` | integer | no | default 1 |

**Indexes:** `ix_assessments_course (course_id, status)`, `uq_assessments_name (course_id, name)`, `ix_assessments_type (course_id, type)`.

### 7.3 `assessment_questions`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `assessment_id` | uuid | no | FK → `assessments(id)` CASCADE |
| `parent_question_id` | uuid | yes | FK → `assessment_questions(id)` CASCADE |
| `label` | varchar(30) | no | e.g., `1a` |
| `sequence` | smallint | no | — |
| `max_marks` | numeric(10,2) | no | CHECK > 0 |
| `is_subquestion` | boolean | no | default false |
| `status` | varchar(20) | no | `ACTIVE`, `INACTIVE` |

**Indexes:** `uq_assessment_questions_label (assessment_id, label)`, `ix_assessment_questions_parent (parent_question_id)`, `ix_assessment_questions_order (assessment_id, sequence)`.
**Rule:** a sub-question's max marks contribute to the parent total per configured rule; validate in the domain.

### 7.4 `question_choice_groups`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `assessment_id` | uuid | no | FK → `assessments(id)` CASCADE |
| `code` | varchar(30) | no | e.g., `G1` |
| `name` | varchar(100) | yes | — |
| `selection_rule` | varchar(20) | no | `BEST_OF`, `MANDATORY`, `ALL`, `CUSTOM` |
| `select_count` | smallint | yes | required for `CUSTOM`; CHECK > 0 |
| `sequence` | smallint | no | — |

**Indexes:** `uq_choice_groups (assessment_id, code)`.

### 7.5 `question_choice_members` **[+]**

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `group_id` | uuid | no | FK → `question_choice_groups(id)` CASCADE |
| `question_id` | uuid | no | FK → `assessment_questions(id)` CASCADE |
| `option_key` | varchar(30) | no | bundle identifier, e.g., `OPTION_A` |
| `sequence` | smallint | no | — |

**Indexes:** `uq_choice_members (group_id, question_id)`, `ix_choice_members_question (question_id)`.
**Note:** the "best-of" bundle is the set of questions sharing an `option_key` within a group.

### 7.6 `question_co_mapping`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `question_id` | uuid | no | FK → `assessment_questions(id)` CASCADE |
| `course_outcome_id` | uuid | no | FK → `course_outcomes(id)` RESTRICT |
| `weight` | numeric(5,2) | yes | used only when multi-CO mapping is allowed |
| `created_by` / `created_at` | uuid / timestamptz | no | — |

**Indexes:** `uq_question_co (question_id, course_outcome_id)`, `ix_question_co_co (course_outcome_id)`.
**Constraint:** the CO must belong to the same course as the assessment; enforce in service (cross-table check).

---

## 8. Marks and Attendance

### 8.1 `student_marks`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `assessment_id` | uuid | no | FK → `assessments(id)` |
| `question_id` | uuid | no | FK → `assessment_questions(id)` |
| `student_id` | uuid | no | FK → `students(id)` |
| `obtained_marks` | numeric(10,2) | yes | CHECK ≥ 0 |
| `status` | varchar(20) | no | `NOT_ENTERED`, `ENTERED`, `ABSENT`, `WITHHELD`, `EXEMPT` |
| `source` | varchar(20) | no | `MANUAL`, `IMPORT` |
| `entered_by` | uuid | yes | FK → `users(id)` |
| `created_at` / `updated_at` | timestamptz | no | — |
| `version` | integer | no | default 1 |

**Indexes:** `uq_student_marks (assessment_id, question_id, student_id)`, `ix_marks_student (student_id, assessment_id)`, `ix_marks_assessment (assessment_id)`.
**Checks:**
- `obtained_marks <= question.max_marks` cannot be a simple FK check; enforce in service and a validation query/test.
- `CHECK ((status = 'ENTERED' AND obtained_marks IS NOT NULL) OR (status <> 'ENTERED' AND obtained_marks IS NULL))` — confirm zero handling; zero is `ENTERED` with `0.00`.
- Unique key prevents duplicate marks.

### 8.2 `attendance`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` |
| `student_id` | uuid | no | FK → `students(id)` |
| `classes_conducted` | integer | no | CHECK ≥ 0 |
| `classes_attended` | integer | no | CHECK ≥ 0 AND ≤ `classes_conducted` |
| `updated_by` | uuid | yes | FK → `users(id)` |
| `updated_at` | timestamptz | no | — |
| `version` | integer | no | default 1 |

**Indexes:** `uq_attendance (course_id, student_id)`, `ix_attendance_student (student_id)`.

### 8.3 `assessment_config`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `course_id` | uuid | yes | FK → `courses(id)` CASCADE (null = institution default) |
| `config_key` | varchar(80) | no | e.g., `ATTENDANCE_ENABLED` |
| `config_value` | jsonb | no | — |
| `effective_from` | date | no | — |
| `created_by` | uuid | yes | FK → `users(id)` |
| `created_at` | timestamptz | no | — |

**Indexes:** `uq_assessment_config (institution_id, course_id, config_key, effective_from)`; `ix_assessment_config_key (config_key)`.
**Notes:** academic thresholds/weights belong in `calculation_policy_versions`, not here. This table is for assessment defaults only.

---

## 9. Calculation Policy, Runs, and Results

> Formula definitions live in [11 — Calculation Logic](11-CALCULATION-LOGIC.md). This section defines only storage.

### 9.1 `calculation_policy_versions`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `version_label` | varchar(40) | no | e.g., `2026-27-v1` |
| `status` | varchar(20) | no | `DRAFT`, `ACTIVE`, `RETIRED` |
| `formative_weight` | numeric(5,2) | no | CHECK 0–100; workbook `AT1=50` |
| `summative_weight` | numeric(5,2) | no | CHECK 0–100; workbook `AT2=50` |
| `direct_weight` | numeric(5,2) | no | CHECK 0–100; workbook `AT3=90` |
| `indirect_weight` | numeric(5,2) | no | CHECK 0–100; workbook `AT4=10` |
| `target_student_score` | numeric(5,2) | no | CHECK 0–100; workbook `T5=60` |
| `threshold_level1` | numeric(5,2) | no | workbook `AX1=50` |
| `threshold_level2` | numeric(5,2) | no | workbook `AX2=60` |
| `threshold_level3` | numeric(5,2) | no | workbook `AX3=70` |
| `rounding_mode` | varchar(10) | no | `UP` (Excel `ROUNDUP`), default `UP` |
| `rounding_scale` | smallint | no | default 2 |
| `summative_max_marks` | numeric(10,2) | yes | workbook setting 50 (summative source `[PENDING OQ-05]`) |
| `co_count` | smallint | yes | null until explicitly configured (`[PENDING OQ-03]`) |
| `config_payload` | jsonb | no | full immutable snapshot of every value used by a run |
| `effective_from` | date | no | — |
| `approved_by` | uuid | yes | FK → `users(id)` |
| `approved_at` | timestamptz | yes | — |
| `created_by` | uuid | yes | FK → `users(id)` |
| `created_at` | timestamptz | no | default `now()` |
| `version` | integer | no | default 1 |

**Indexes:** `uq_policy_version (institution_id, version_label)`, `ix_policy_status (institution_id, status)`.
**Constraints:**
- `CHECK (threshold_level1 < threshold_level2 AND threshold_level2 < threshold_level3)`.
- `CHECK (formative_weight + summative_weight = 100)` and `CHECK (direct_weight + indirect_weight = 100)` where the approved policy requires totals of 100 (spec §18).
- Partial unique `uq_policy_active ON calculation_policy_versions(institution_id) WHERE status='ACTIVE'` — only one active policy per institution.
- A policy row that has been referenced by a run is immutable; edits create a new version.

### 9.2 `calculation_runs`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` |
| `policy_version_id` | uuid | no | FK → `calculation_policy_versions(id)` RESTRICT |
| `run_type` | varchar(20) | no | `FULL`, `CO_ONLY`, `PO_ONLY`, `RECALCULATION` |
| `status` | varchar(20) | no | `QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED`, `STALE`, `SUPERSEDED` |
| `is_current` | boolean | no | default false; only one current successful run per course |
| `input_hash` | varchar(64) | no | SHA-256 of marks, mappings, attendance, survey, policy inputs |
| `supersedes_run_id` | uuid | yes | FK → `calculation_runs(id)` |
| `triggered_by` | uuid | yes | FK → `users(id)`; null for scheduled/system |
| `trigger_reason` | varchar(80) | no | `MANUAL`, `MARKS_CHANGED`, `MAPPING_CHANGED`, `POLICY_CHANGED`, `SURVEY_CLOSED`, `IMPORT` |
| `student_count` | integer | yes | number of students included |
| `error_code` | varchar(60) | yes | stable machine code |
| `error_message` | text | yes | user-safe summary |
| `started_at` | timestamptz | yes | — |
| `completed_at` | timestamptz | yes | — |
| `created_at` | timestamptz | no | default `now()` |
| `trace_json` | jsonb | yes | run-level diagnostics (not a substitute for per-result traces) |

**Indexes:** `ix_runs_course (course_id, created_at DESC)`, `ix_runs_status (status)`, `ix_runs_policy (policy_version_id)`.
**Constraints:** partial unique `uq_run_current ON calculation_runs(course_id) WHERE is_current AND status='SUCCEEDED'`.
**Rule:** runs are immutable. Recalculating inserts a new run, flips the previous `is_current` to false, and sets its status to `SUPERSEDED`. Never update result rows in place.

### 9.3 `student_co_results`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `calculation_run_id` | uuid | no | FK → `calculation_runs(id)` CASCADE |
| `course_id` | uuid | no | FK → `courses(id)` (denormalized for query) |
| `student_id` | uuid | no | FK → `students(id)` |
| `course_outcome_id` | uuid | no | FK → `course_outcomes(id)` |
| `earned_marks` | numeric(10,2) | no | CHECK ≥ 0 |
| `max_marks` | numeric(10,2) | no | CHECK ≥ 0 |
| `percentage` | numeric(7,2) | yes | null when `max_marks = 0` (guard) |
| `mapped_question_count` | integer | no | CHECK ≥ 0 |
| `counted_in_denominator` | boolean | no | true when max marks > 0 and student eligible |
| `trace_json` | jsonb | no | per-CO contribution detail (question → marks) |

**Indexes:** `uq_student_co (calculation_run_id, student_id, course_outcome_id)`, `ix_student_co_student (student_id, course_id)`, `ix_student_co_run (calculation_run_id)`.
**Rule:** duplicate prevention is by unique key, never by roster row position.

### 9.4 `course_co_attainment`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `calculation_run_id` | uuid | no | FK → `calculation_runs(id)` CASCADE |
| `course_id` | uuid | no | FK → `courses(id)` |
| `course_outcome_id` | uuid | no | FK → `course_outcomes(id)` |
| `formative_percent` | numeric(7,2) | yes | percentage of students at/above target |
| `formative_level` | smallint | yes | CHECK 0–3 |
| `summative_percent` | numeric(7,2) | yes | — |
| `summative_level` | smallint | yes | CHECK 0–3 |
| `direct_value` | numeric(7,2) | yes | weighted formative/summative |
| `indirect_percent` | numeric(7,2) | yes | from CES |
| `indirect_level` | smallint | yes | CHECK 0–3 |
| `final_value` | numeric(7,2) | yes | `ROUNDUP(direct*0.9 + indirect*0.1, 2)` |
| `target_percent` | numeric(7,2) | yes | policy target for the cycle |
| `gap_value` | numeric(7,2) | yes | target − observed |
| `students_considered` | integer | yes | denominator used |
| `students_at_or_above_target` | integer | yes | numerator used |
| `trace_json` | jsonb | no | thresholds, counts, weights applied |

**Indexes:** `uq_course_co (calculation_run_id, course_outcome_id)`, `ix_course_co_course (course_id, course_outcome_id)`.
**Note:** the average row in the workbook is a presentation aggregate. Store per-CO rows; compute the average at query/report time (or in `report_snapshots`) so the aggregation rule stays explicit.

### 9.5 `co_po_mappings`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` CASCADE |
| `course_outcome_id` | uuid | no | FK → `course_outcomes(id)` CASCADE |
| `outcome_type` | varchar(10) | no | `PO`, `PSO` |
| `program_outcome_id` | uuid | yes | FK → `program_outcomes(id)` |
| `pso_id` | uuid | yes | FK → `program_specific_outcomes(id)` |
| `strength` | smallint | no | CHECK 0–3 (0 = no mapping) |
| `created_by` / `updated_by` | uuid | yes | FK → `users(id)` |
| `created_at` / `updated_at` | timestamptz | no | — |
| `version` | integer | no | default 1 |

**Indexes:** `uq_co_po (course_id, course_outcome_id, program_outcome_id)` partial where `outcome_type='PO'`; `uq_co_pso (course_id, course_outcome_id, pso_id)` partial where `outcome_type='PSO'`; `ix_mapping_course (course_id)`.
**Constraints:** `CHECK ((outcome_type='PO' AND program_outcome_id IS NOT NULL AND pso_id IS NULL) OR (outcome_type='PSO' AND pso_id IS NOT NULL AND program_outcome_id IS NULL))`.
**Rule:** mappings are versioned; a run stores the mapping snapshot in its policy/input hash and traces. Editing a mapping marks results stale.

### 9.6 `po_pso_results`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `calculation_run_id` | uuid | no | FK → `calculation_runs(id)` CASCADE |
| `course_id` | uuid | no | FK → `courses(id)` |
| `outcome_type` | varchar(10) | no | `PO`, `PSO` |
| `program_outcome_id` | uuid | yes | FK → `program_outcomes(id)` |
| `pso_id` | uuid | yes | FK → `program_specific_outcomes(id)` |
| `direct_weighted_sum` | numeric(10,2) | yes | Σ `ROUNDUP(CO grade × strength / 3, 2)` |
| `direct_max_weight` | numeric(10,2) | yes | Σ strengths |
| `direct_percent` | numeric(7,2) | yes | weighted sum ÷ max weight × 100 |
| `direct_grade` | numeric(7,2) | yes | `ROUNDUP(percent × avg weight ÷ 100, 2)` |
| `indirect_weighted_sum` | numeric(10,2) | yes | — |
| `indirect_max_weight` | numeric(10,2) | yes | — |
| `indirect_percent` | numeric(7,2) | yes | — |
| `indirect_grade` | numeric(7,2) | yes | — |
| `average_mapping_weight` | numeric(5,2) | yes | semantics `[PENDING OQ-07]` |
| `combined_grade` | numeric(7,2) | yes | only if an approved policy defines it (`[PENDING OQ-07]`) |
| `gap_value` | numeric(7,2) | yes | target − observed |
| `trace_json` | jsonb | no | per-CO contributions and weights |

**Indexes:** `uq_po_result (calculation_run_id, program_outcome_id)` partial where `outcome_type='PO'`; `uq_pso_result (calculation_run_id, pso_id)` partial where `outcome_type='PSO'`; `ix_po_result_course (course_id)`.
**Constraints:** same exactly-one-outcome check as `co_po_mappings`.
**Note:** the spec states direct and indirect values are shown separately; a combined PO/PSO grade is **not** confirmed. Leave `combined_grade` null unless a decision record approves it.

---

## 10. Course End Survey (CES)

### 10.1 `survey_templates`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `course_id` | uuid | yes | FK → `courses(id)` CASCADE; null = reusable institution template |
| `name` | varchar(150) | no | — |
| `version` | integer | no | default 1 |
| `status` | varchar(20) | no | `DRAFT`, `PUBLISHED`, `CLOSED`, `ARCHIVED` |
| `is_anonymous` | boolean | no | default true |
| `opens_at` | timestamptz | yes | — |
| `closes_at` | timestamptz | yes | CHECK closes > opens when both present |
| `target_respondents` | integer | yes | CHECK ≥ 0 |
| `created_by` | uuid | yes | FK → `users(id)` |
| `created_at` / `updated_at` | timestamptz | no | — |

**Indexes:** `uq_survey_template (institution_id, course_id, name, version)`, `ix_survey_status (course_id, status)`.
**Rule:** publishing freezes the question set; changing questions creates a new version.

### 10.2 `survey_questions`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `template_id` | uuid | no | FK → `survey_templates(id)` CASCADE |
| `code` | varchar(10) | no | `Q1`…`Q6` |
| `sequence` | smallint | no | — |
| `text` | text | no | — |
| `question_type` | varchar(20) | no | `RATING`, `TEXT` |
| `course_outcome_id` | uuid | yes | FK → `course_outcomes(id)`; CES→CO link `[PENDING OQ-06]` |
| `aggregation_rule` | varchar(20) | no | `ALL_RATINGS`, `POSITIVE_ONLY`, `CUSTOM`; Q6 anomaly `[PENDING OQ-04]` |
| `weight` | numeric(5,2) | yes | used only when a weighted survey policy is approved |
| `is_required` | boolean | no | default true |

**Indexes:** `uq_survey_question_code (template_id, code)`, `ix_survey_question_order (template_id, sequence)`.

### 10.3 `survey_rating_options`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `template_id` | uuid | no | FK → `survey_templates(id)` CASCADE |
| `value` | smallint | no | CHECK 0–4 |
| `label` | varchar(80) | no | e.g., `Zero (No Ability)` |
| `display_order` | smallint | no | — |

**Indexes:** `uq_rating_option (template_id, value)`.
**Seed per template:** 0 Zero (No Ability); 1 One (Some Ability); 2 Two (Adequate Ability); 3 Three (More than Adequate Ability); 4 Four (High Ability).

### 10.4 `survey_responses`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `template_id` | uuid | no | FK → `survey_templates(id)` CASCADE |
| `course_id` | uuid | no | FK → `courses(id)` |
| `student_id` | uuid | yes | FK → `students(id)`; null when anonymous |
| `respondent_token` | varchar(128) | no | salted hash / opaque token for duplicate control |
| `status` | varchar(20) | no | `SUBMITTED`, `VOID` |
| `submitted_at` | timestamptz | no | default `now()` |
| `ip_hash` | varchar(128) | yes | salted; never raw IP for surveys |

**Indexes:** `uq_survey_response (template_id, respondent_token)`, `ix_survey_response_course (course_id, submitted_at)`.
**Rule:** duplicate-response control is enforced by the unique key, not by name. Anonymity means student identity is not retrievable from the response.

### 10.5 `survey_answers`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `response_id` | uuid | no | FK → `survey_responses(id)` CASCADE |
| `question_id` | uuid | no | FK → `survey_questions(id)` CASCADE |
| `rating_value` | smallint | yes | CHECK 0–4, required for `RATING` |
| `text_answer` | text | yes | required for `TEXT` |

**Indexes:** `uq_survey_answer (response_id, question_id)`, `ix_survey_answer_question (question_id)`.
**Constraint:** `CHECK ((rating_value IS NOT NULL) <> (text_answer IS NOT NULL))` — exactly one answer form.

---

## 11. Action Plan

### 11.1 `action_plans`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` |
| `academic_year_id` | uuid | yes | FK → `academic_years(id)` |
| `calculation_run_id` | uuid | yes | FK → `calculation_runs(id)` SET NULL (source metrics) |
| `status` | varchar(20) | no | `DRAFT`, `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, `RETURNED`, `CLOSED` |
| `target_percent` | numeric(7,2) | yes | target used for gap detection |
| `prepared_by` | uuid | yes | FK → `users(id)` |
| `submitted_at` | timestamptz | yes | — |
| `reviewed_by` | uuid | yes | FK → `users(id)` (HOD) |
| `reviewed_at` | timestamptz | yes | — |
| `review_comments` | text | yes | — |
| `created_at` / `updated_at` | timestamptz | no | — |
| `version` | integer | no | default 1 |

**Indexes:** `ix_action_plan_course (course_id, academic_year_id)`, `ix_action_plan_status (status)`, `uq_action_plan (course_id, academic_year_id)` if one plan per course-year is approved.
**Rule:** submit and review transitions are audited; a reviewer cannot be the preparer when separation of duties is required.

### 11.2 `action_plan_actions`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `action_plan_id` | uuid | no | FK → `action_plans(id)` CASCADE |
| `serial_no` | smallint | no | — |
| `outcome_type` | varchar(10) | yes | `CO`, `PO`, `PSO` |
| `course_outcome_id` | uuid | yes | FK → `course_outcomes(id)` |
| `program_outcome_id` | uuid | yes | FK → `program_outcomes(id)` |
| `pso_id` | uuid | yes | FK → `program_specific_outcomes(id)` |
| `target_value` | numeric(7,2) | yes | — |
| `attainment_value` | numeric(7,2) | yes | observed value |
| `gap_value` | numeric(7,2) | yes | target − observed |
| `gap_unit` | varchar(20) | no | `PERCENT`, `LEVEL`, `MARKS` |
| `observation` | text | yes | faculty-editable |
| `action_proposed` | text | yes | faculty-editable |
| `owner_user_id` | uuid | yes | FK → `users(id)` |
| `due_date` | date | yes | — |
| `status` | varchar(20) | no | `OPEN`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| `action_taken` | text | yes | recorded in the next cycle |
| `change_observed` | text | yes | recorded in the next cycle |
| `source_metrics` | jsonb | yes | measured values that grounded any draft |
| `is_ai_draft` | boolean | no | default false |
| `ai_metadata` | jsonb | yes | model/prompt metadata if AI drafting is enabled |

**Indexes:** `ix_action_plan_actions_plan (action_plan_id, serial_no)`, `ix_action_plan_actions_status (status)`.
**Rule:** AI-generated text is draft-only; it is never auto-finalized (spec §17).

---

## 12. Reporting, Jobs, Audit, Notifications

### 12.1 `report_snapshots`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `course_id` | uuid | no | FK → `courses(id)` |
| `calculation_run_id` | uuid | no | FK → `calculation_runs(id)` RESTRICT |
| `policy_version_id` | uuid | no | FK → `calculation_policy_versions(id)` RESTRICT |
| `report_type` | varchar(40) | no | `CO_ATTAINMENT`, `PO_PSO_ATTAINMENT`, `STUDENT_REPORT`, `COURSE_SUMMARY`, `ACTION_PLAN` |
| `scope_type` | varchar(20) | no | `COURSE`, `ASSESSMENT`, `STUDENT` |
| `scope_id` | uuid | yes | — |
| `payload` | jsonb | no | immutable rendered data (values + mappings + metadata) |
| `file_ref` | varchar(500) | yes | object storage key |
| `checksum` | varchar(64) | yes | integrity check of the generated file |
| `generated_by` | uuid | yes | FK → `users(id)` |
| `generated_at` | timestamptz | no | default `now()` |
| `version` | integer | no | default 1 |

**Indexes:** `ix_report_course (course_id, report_type, generated_at DESC)`, `ix_report_run (calculation_run_id)`.
**Rule:** snapshots preserve the values and mappings used at generation time; they are never regenerated in place.

### 12.2 `export_jobs`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `report_type` | varchar(40) | no | — |
| `scope_type` | varchar(20) | no | `COURSE`, `ASSESSMENT`, `STUDENT` |
| `course_id` | uuid | yes | FK → `courses(id)` |
| `report_snapshot_id` | uuid | yes | FK → `report_snapshots(id)` |
| `format` | varchar(10) | no | `XLSX`, `PDF`, `CSV` |
| `status` | varchar(20) | no | job status enum |
| `progress` | smallint | no | CHECK 0–100, default 0 |
| `file_ref` | varchar(500) | yes | — |
| `requested_by` | uuid | yes | FK → `users(id)` |
| `idempotency_key` | varchar(100) | yes | UNIQUE where not null |
| `error_code` | varchar(60) | yes | — |
| `error_message` | text | yes | — |
| `created_at` / `started_at` / `completed_at` | timestamptz | yes | — |

**Indexes:** `ix_export_status (status, created_at)`, `uq_export_idempotency (idempotency_key)`.

### 12.3 `import_jobs`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `import_type` | varchar(20) | no | `ROSTER`, `MARKS`, `CO_MAPPING`, `PO_MAPPING`, `LEGACY_WORKBOOK` |
| `course_id` | uuid | yes | FK → `courses(id)` |
| `assessment_id` | uuid | yes | FK → `assessments(id)` |
| `status` | varchar(20) | no | job status enum |
| `original_filename` | varchar(255) | no | — |
| `file_ref` | varchar(500) | no | object storage key |
| `file_checksum` | varchar(64) | no | duplicate detection |
| `preview` | jsonb | yes | recognized columns/rows and mapping |
| `validation_summary` | jsonb | yes | counts + row-level warnings/errors |
| `idempotency_key` | varchar(100) | yes | UNIQUE where not null |
| `confirmed_at` | timestamptz | yes | — |
| `imported_rows` | integer | yes | — |
| `warning_count` | integer | yes | — |
| `error_count` | integer | yes | — |
| `requested_by` | uuid | yes | FK → `users(id)` |
| `created_at` / `completed_at` | timestamptz | yes | — |

**Indexes:** `ix_import_status (status, created_at)`, `uq_import_idempotency (idempotency_key)`, `ix_import_checksum (import_type, file_checksum)`.
**Rule:** the source file and metadata are retained for traceability. Preview is mandatory before a confirmed transactional import.

### 12.4 `audit_logs`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `institution_id` | uuid | no | FK → `institutions(id)` |
| `actor_user_id` | uuid | yes | FK → `users(id)`; null for system |
| `action` | varchar(80) | no | e.g., `MARKS_UPDATED`, `POLICY_ACTIVATED` |
| `entity_type` | varchar(60) | no | table/domain name |
| `entity_id` | uuid | yes | affected record |
| `before_data` | jsonb | yes | JSON diff/before snapshot |
| `after_data` | jsonb | yes | JSON diff/after snapshot |
| `reason` | text | yes | required for unlock/config actions where policy demands |
| `ip_hash` | varchar(128) | yes | salted, never raw for student-sensitive actions |
| `user_agent` | varchar(300) | yes | — |
| `correlation_id` | varchar(64) | yes | request trace |
| `created_at` | timestamptz | no | default `now()` |

**Indexes:** `ix_audit_entity (entity_type, entity_id, created_at DESC)`, `ix_audit_actor (actor_user_id, created_at DESC)`, `ix_audit_action (action, created_at DESC)`, `ix_audit_institution (institution_id, created_at DESC)`.
**Rule:** append-only. No update or delete path exists in the application; retention is handled by an approved archival job that writes to cold storage before pruning.

### 12.5 `notifications`

| Column | Type | Null | Key / Constraint |
|---|---|---|---|
| `id` | uuid | no | PK |
| `user_id` | uuid | no | FK → `users(id)` CASCADE |
| `type` | varchar(40) | no | e.g., `REVIEW_DECISION`, `JOB_COMPLETED`, `MISSING_DATA` |
| `title` | varchar(200) | no | — |
| `body` | text | yes | no unnecessary PII |
| `entity_type` | varchar(60) | yes | — |
| `entity_id` | uuid | yes | — |
| `read_at` | timestamptz | yes | null = unread |
| `dedupe_key` | varchar(120) | yes | UNIQUE where not null |
| `created_at` | timestamptz | no | default `now()` |

**Indexes:** `ix_notifications_user (user_id, read_at, created_at DESC)`, `uq_notification_dedupe (dedupe_key)`.

---

## 13. Entity-Relationship Overview

### 13.1 Academic structure → assessment → marks

```mermaid
erDiagram
    INSTITUTIONS ||--o{ DEPARTMENTS : contains
    INSTITUTIONS ||--o{ ACADEMIC_YEARS : defines
    DEPARTMENTS ||--o{ SECTIONS : has
    ACADEMIC_YEARS ||--o{ SEMESTERS : has
    DEPARTMENTS ||--o{ COURSES : offers
    SEMESTERS ||--o{ COURSES : schedules
    SECTIONS ||--o{ COURSES : groups
    COURSES ||--o{ COURSE_FACULTY : assigned
    USERS ||--o{ COURSE_FACULTY : teaches
    COURSES ||--o{ COURSE_OUTCOMES : defines
    COURSES ||--o{ ASSESSMENTS : has
    COURSES ||--o{ ENROLLMENTS : enrolls
    STUDENTS ||--o{ ENROLLMENTS : studies
    ASSESSMENTS ||--o{ ASSESSMENT_QUESTIONS : contains
    ASSESSMENT_QUESTIONS ||--o{ QUESTION_CHOICE_MEMBERS : grouped
    QUESTION_CHOICE_GROUPS ||--o{ QUESTION_CHOICE_MEMBERS : contains
    ASSESSMENT_QUESTIONS ||--o{ QUESTION_CO_MAPPING : maps
    COURSE_OUTCOMES ||--o{ QUESTION_CO_MAPPING : receives
    ASSESSMENT_QUESTIONS ||--o{ STUDENT_MARKS : scored
    STUDENTS ||--o{ STUDENT_MARKS : earns
    COURSES ||--o{ ATTENDANCE : tracks
    STUDENTS ||--o{ ATTENDANCE : attends
```

### 13.2 Calculation and attainment

```mermaid
erDiagram
    CALCULATION_POLICY_VERSIONS ||--o{ CALCULATION_RUNS : governs
    COURSES ||--o{ CALCULATION_RUNS : calculates
    CALCULATION_RUNS ||--o{ STUDENT_CO_RESULTS : produces
    CALCULATION_RUNS ||--o{ COURSE_CO_ATTAINMENT : produces
    CALCULATION_RUNS ||--o{ PO_PSO_RESULTS : produces
    STUDENTS ||--o{ STUDENT_CO_RESULTS : receives
    COURSE_OUTCOMES ||--o{ STUDENT_CO_RESULTS : measured
    COURSE_OUTCOMES ||--o{ COURSE_CO_ATTAINMENT : measured
    COURSES ||--o{ CO_PO_MAPPINGS : maps
    COURSE_OUTCOMES ||--o{ CO_PO_MAPPINGS : maps
    PROGRAM_OUTCOMES ||--o{ CO_PO_MAPPINGS : receives
    PROGRAM_SPECIFIC_OUTCOMES ||--o{ CO_PO_MAPPINGS : receives
    PROGRAM_OUTCOMES ||--o{ PO_PSO_RESULTS : reports
    PROGRAM_SPECIFIC_OUTCOMES ||--o{ PO_PSO_RESULTS : reports
    CALCULATION_RUNS ||--o{ REPORT_SNAPSHOTS : freezes
    CALCULATION_RUNS ||--o{ ACTION_PLANS : grounds
```

### 13.3 Survey → action plan → reporting

```mermaid
erDiagram
    COURSES ||--o{ SURVEY_TEMPLATES : surveys
    SURVEY_TEMPLATES ||--o{ SURVEY_QUESTIONS : asks
    SURVEY_TEMPLATES ||--o{ SURVEY_RATING_OPTIONS : offers
    SURVEY_TEMPLATES ||--o{ SURVEY_RESPONSES : collects
    SURVEY_RESPONSES ||--o{ SURVEY_ANSWERS : contains
    SURVEY_QUESTIONS ||--o{ SURVEY_ANSWERS : answered
    COURSES ||--o{ ACTION_PLANS : plans
    ACTION_PLANS ||--o{ ACTION_PLAN_ACTIONS : lists
    ACTION_PLANS ||--o{ NOTIFICATIONS : triggers
    REPORT_SNAPSHOTS ||--o{ EXPORT_JOBS : exports
    COURSES ||--o{ IMPORT_JOBS : imports
```

---

## 14. Index Summary

| Table | Required indexes |
|---|---|
| `users` | `(institution_id, lower(email))` unique; `(institution_id, status)` |
| `students` | `(institution_id, usn)` unique; `(department_id)`; `(institution_id, full_name)` |
| `courses` | `(institution_id, code, academic_year_id, semester_id, section_id)` unique; `(academic_year_id, semester_id)` |
| `enrollments` | `(course_id, student_id)` unique; `(student_id)` |
| `assessments` | `(course_id, status)`; `(course_id, name)` unique |
| `assessment_questions` | `(assessment_id, label)` unique; `(assessment_id, sequence)` |
| `student_marks` | `(assessment_id, question_id, student_id)` unique; `(assessment_id)`; `(student_id, assessment_id)` |
| `attendance` | `(course_id, student_id)` unique; `(student_id)` |
| `calculation_runs` | `(course_id, created_at DESC)`; `(status)`; partial unique current run |
| `student_co_results` | `(calculation_run_id, student_id, course_outcome_id)` unique; `(calculation_run_id)`; `(student_id, course_id)` |
| `course_co_attainment` | `(calculation_run_id, course_outcome_id)` unique |
| `co_po_mappings` | partial unique per target; `(course_id)` |
| `po_pso_results` | partial unique per target; `(course_id)` |
| `survey_responses` | `(template_id, respondent_token)` unique |
| `action_plans` | `(course_id, academic_year_id)`; `(status)` |
| `report_snapshots` | `(course_id, report_type, generated_at DESC)` |
| `import_jobs` / `export_jobs` | idempotency unique; `(status, created_at)` |
| `audit_logs` | `(entity_type, entity_id, created_at DESC)`; `(actor_user_id, created_at DESC)`; `(institution_id, created_at DESC)` |

**General rules**

- Every foreign key is indexed.
- Every high-cardinality filter used by a list screen is indexed.
- Composite index order follows equality-first, range-second.
- No index on `payload`/`trace_json` unless a specific query requires it; use GIN only on measured need.
- Review index bloat after Phase 3 with real query plans.

---

## 15. Migration Order

Forward-only Flyway migrations. Names are illustrative (`[PROPOSED]`); final numbering is set in Phase 1.

| Order | Migration | Creates |
|---|---|---|
| 1 | `V001__institutions_departments.sql` | `institutions`, `departments`, `branches` (gated OQ-10) |
| 2 | `V002__academic_calendar.sql` | `academic_years`, `semesters`, `sections` |
| 3 | `V003__identity_roles.sql` | `users`, `roles`, `user_roles` + role seed |
| 4 | `V004__students.sql` | `students` |
| 5 | `V005__courses_outcomes.sql` | `courses`, `course_faculty`, `course_outcomes`, `program_outcomes`, `program_specific_outcomes` |
| 6 | `V006__enrollments.sql` | `enrollments` |
| 7 | `V007__assessments.sql` | `assessment_templates`, `assessments`, `assessment_questions`, `question_choice_groups`, `question_choice_members`, `question_co_mapping` |
| 8 | `V008__marks_attendance.sql` | `student_marks`, `attendance`, `assessment_config` |
| 9 | `V009__calculation_policy.sql` | `calculation_policy_versions` + initial policy seed (pending approval) |
| 10 | `V010__calculation_runs.sql` | `calculation_runs`, `student_co_results`, `course_co_attainment` |
| 11 | `V011__po_pso.sql` | `co_po_mappings`, `po_pso_results` |
| 12 | `V012__survey.sql` | `survey_templates`, `survey_questions`, `survey_rating_options`, `survey_responses`, `survey_answers` |
| 13 | `V013__action_plan.sql` | `action_plans`, `action_plan_actions` |
| 14 | `V014__reporting_jobs.sql` | `report_snapshots`, `export_jobs`, `import_jobs` |
| 15 | `V015__audit_notifications.sql` | `audit_logs`, `notifications` |
| 16 | `V016__indexes_constraints.sql` | Deferred indexes, partial unique indexes, check constraints |

**Migration rules**

- One logical change per migration; never edit an applied migration.
- Seed data (roles, rating options, PO labels) is idempotent and versioned.
- Destructive changes require a staged expand/migrate/contract plan and a rollback note.
- Every migration is tested against a restored production-like snapshot before release.
- Schema changes require a documentation update in this file and in `16`.

**Implementation note (2026-12-07).** The applied schema uses real migrations `V1`–`V14`
(`V13__calculation_runs.sql`, `V14__constraint_and_index_corrections.sql`), not the illustrative
`V001`–`V016` numbering above. `V13` adds the run header required by §9.2; `V14` closes the
constraint/index defects recorded in [ADR-010](decisions/ADR-010-forward-only-database-corrections.md).
The academic defaults called out as pending in §9.1 and §10.2 are unchanged until their decisions
are approved.

---

## 16. Data Retention and Deletion

| Data | Retention | Deletion approach |
|---|---|---|
| Marks, results, snapshots | Academic retention policy `[PENDING]` | Never hard-deleted; archive/retain |
| Audit logs | At least the institution's audit period `[PENDING]` | Append-only; archived to cold storage |
| Source import files | Retention for traceability `[PENDING]` | Object storage lifecycle + metadata retained |
| Survey responses | Aggregates retained; raw responses per policy `[PENDING]` | Anonymize/aggregate; purge raw on schedule |
| Drafts (unconfirmed imports, draft plans) | Short-lived `[PENDING]` | Safe to purge after expiry |
| Users | Deactivation, not deletion | `status=INACTIVE`; history retained |
| Students | Academic history retained | Deactivate; never silently remove from historical results |

**Rules**

- No cascade delete may reach calculation results, report snapshots, or audit logs.
- Student removal from a roster does not delete their historical marks/results.
- A deletion request must be resolved by a documented policy decision, not an ad-hoc query.
- Backups follow the same retention and encryption requirements as production.

---

## 17. Seed and Reference Data

| Seed | Content | Status |
|---|---|---|
| Roles | `SYSTEM_ADMIN`, `HOD_REVIEWER`, `COURSE_FACULTY`, `STUDENT` | `[CONFIRMED — SPEC]` |
| PO labels | PO1–PO12 with the spec's published labels | `[CONFIRMED — SPEC §16]` |
| PSO labels | Institution/course-specific | `[PENDING]` |
| Rating options | 0–4 with spec labels | `[CONFIRMED — SPEC §14]` |
| Initial policy | Workbook values AT1–AT4, T5, AX1–AX3 | `[PENDING APPROVAL]` — seeded as `DRAFT`, not `ACTIVE` |
| Assessment templates | CIE-I/II/III structures from the workbook | `[PROPOSED]` — editable, not hard-coded |

- Seeds are idempotent (`ON CONFLICT DO NOTHING` / upsert by natural key).
- No seed may include real student data.
- The initial policy is **not activated** until the academic owner approves it (OQ-09).

### 17.1 Programme Outcome labels `[CONFIRMED — SPEC §16]`

Seed `program_outcomes` with the specification's published PO labels. Labels are stored per programme and may be worded locally, but the default seed is:

| Code | Label |
|---|---|
| PO1 | Apply Knowledge |
| PO2 | Solve Problems |
| PO3 | Design/Development of Solution |
| PO4 | Conduct Investigations |
| PO5 | Use Modern Tools |
| PO6 | Engineer and Society |
| PO7 | Environment and Sustainability |
| PO8 | Professional Ethics |
| PO9 | Individual and Team Work |
| PO10 | Communicate Effectively |
| PO11 | Project Management and Finance |
| PO12 | Life-long Learning |

**PSO1–PSO3** are institution/course-specific labels and remain `[PENDING]` — do not seed invented wording.

### 17.2 CES rating options `[CONFIRMED — SPEC §14]`

Seed `survey_rating_options` with the five rating categories used by the Course End Survey. The rating value is stored as an integer `0`–`4`; the label is display text:

| Value | Label |
|---|---|
| 0 | Zero (No Ability) |
| 1 | One (Some Ability) |
| 2 | Two (Adequate Ability) |
| 3 | Three (More than Adequate Ability) |
| 4 | Four (High Ability) |

> These are reference labels only. The aggregation rule for CES Q6 is still `[PENDING]` under OQ-04; see [11 — Calculation Logic](11-CALCULATION-LOGIC.md) §11.

---

## 18. Open Database Decisions

| ID | Decision | Blocks |
|---|---|---|
| DB-01 | Whether `branches` exists as a level (OQ-10) | Migration 001 |
| DB-02 | Institution-wide vs programme-wide USN uniqueness (OQ-16) | `students` unique key |
| DB-03 | CO count and labels CO1–CO5 vs CO1–CO6 (OQ-03) | `courses.co_count`, seeds |
| DB-04 | Missing/absent/withheld/exempt denominator policy (OQ-08) | `student_co_results` eligibility |
| DB-05 | CES→CO mapping model (OQ-06) | `survey_questions.course_outcome_id` |
| DB-06 | Q6 aggregation rule (OQ-04) | `survey_questions.aggregation_rule` |
| DB-07 | Whether a combined PO/PSO grade exists (OQ-07) | `po_pso_results.combined_grade` |
| DB-08 | One action plan per course-year? | `action_plans` unique key |
| DB-09 | Retention periods per data class | archival jobs |
| DB-10 | Multi-institution tenancy enforcement (`institution_id` everywhere) | row-level security |

**Tenancy note:** if multi-institution operation is confirmed, evaluate PostgreSQL row-level security in addition to application scope filters. Do not rely on the UI to enforce tenancy.

---

## 19. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 (Part 1) | 2026-12-06 | Conventions, enums, entities #1–25 (institution → assessment config). |
| 1.1 (Part 2) | 2026-12-06 | Calculation, survey, action plan, reporting, jobs, audit, notifications, ER diagrams, indexes, migrations, retention, seeds, open decisions. |
| 1.2 (Part 3) | 2026-12-06 | Documentation audit: added PO1–PO12 and CES 0–4 label reference data (§17.1–17.2). |

**Related documents:** [08 Backend](08-BACKEND-ARCHITECTURE.md) · [10 API](10-API-DOCUMENTATION.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [12 Testing](12-TESTING-STRATEGY.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)
