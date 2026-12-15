# 16 — Traceability Matrix

> **Document ID:** DOC-16
> **Status:** Baseline v1.0 — 2026-12-06. Mappings are `[PROPOSED]` at the document level; requirement IDs are canonical.
> **Sources:** `docs/02-REQUIREMENTS.md` (all FR/NFR IDs), `docs/04-PAGE-STRUCTURE.md` (PG IDs), `docs/10-API-DOCUMENTATION.md` (endpoints), `docs/09-DATABASE-SCHEMA.md` (tables), `docs/12-TESTING-STRATEGY.md` (test suites).
> **Related:** [01 Overview](01-PROJECT-OVERVIEW.md) · [02 Requirements](02-REQUIREMENTS.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md)

---

## 1. How to Read This Matrix

Each row answers: **which module owns the requirement, which page(s) expose it, which API(s) serve it, which table(s) persist it, and which test suite(s) prove it.**

- **Requirement** — stable ID from `02`. Never renumbered; deprecate instead.
- **Module** — owning backend package from `08`.
- **Page** — user-facing screen ID from `04`. A range means the screen set for that capability.
- **API** — representative endpoints from `10`; `*` means the sub-routes of that resource.
- **DB** — primary tables from `09`.
- **Tests** — suite IDs from `12`; individual cases are added during implementation.

**Status of these mappings**

| Aspect | Status |
|---|---|
| Requirement IDs | `[CONFIRMED]` — canonical |
| Module ownership | `[PROPOSED]` |
| Page/API/DB/test links | `[PROPOSED]` — validated at Phase 1/2 kickoff |
| Endpoint granularity | Representative; the OpenAPI contract is authoritative once written |

> A mapping is a design intent, not proof of implementation. The "Implemented" column is added in Phase 1 and tracked per release.

---

## 2. Functional Requirements

| Requirement | Module | Page | API | DB | Tests |
|---|---|---|---|---|---|
| `FR-AUTH-001` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/*; GET /api/me; PATCH /api/users/{id} | users, roles, user_roles, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-002` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/*; GET /api/me; PATCH /api/users/{id} | users, roles, user_roles, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-003` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/password-reset/*; POST /api/users/{id}/password-reset | users, password_reset_tokens, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-004` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/*; GET /api/me; PATCH /api/users/{id} | users, roles, user_roles, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-005` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | GET/PATCH /api/me; POST /api/auth/change-password | users, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-006` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/*; GET /api/me; PATCH /api/users/{id} | users, roles, user_roles, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-007` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/*; GET /api/me; PATCH /api/users/{id} | users, roles, user_roles, audit_logs | T-AUTH, T-AUTHZ |
| `FR-AUTH-008` | auth | PG-01, PG-02, PG-03, PG-80, PG-82 | POST /api/auth/*; GET /api/me; PATCH /api/users/{id} | users, roles, user_roles, audit_logs | T-AUTH, T-AUTHZ |
| `FR-INST-001` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-002` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-003` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-004` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-005` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-006` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-007` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-INST-008` | institution | PG-10, PG-11, PG-12, PG-13, PG-14 | GET/POST /api/institutions, /api/departments, /api/academic-years, /api/semesters, /api/sections | institutions, departments, academic_years, semesters, sections | T-INST |
| `FR-USER-001` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-USER-002` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-USER-003` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-USER-004` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-USER-005` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-USER-006` | auth, excel, jobs, audit | PG-15, PG-80 | POST /api/users/import; POST /api/users/import/{jobId}/confirm | users, user_role, import_jobs, audit_logs | T-AUTHZ, T-IMPORT, T-ADMIN |
| `FR-USER-007` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-USER-008` | auth, audit | PG-15, PG-80 | GET/POST/PATCH /api/users*; PUT /api/users/{id}/roles | users, roles, user_roles, audit_logs | T-AUTHZ, T-ADMIN |
| `FR-COURSE-001` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-002` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-003` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-004` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-005` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-006` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-007` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-008` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-009` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-COURSE-010` | course | PG-16, PG-17, PG-18, PG-19, PG-33, PG-46 | GET/POST/PATCH /api/courses*; /api/courses/{id}/cos; /api/courses/{id}/faculty; /api/program-outcomes; /api/program-specific-outcomes | courses, course_faculty, course_outcomes, program_outcomes, program_specific_outcomes | T-COURSE |
| `FR-STU-001` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-002` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-003` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-004` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-005` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-006` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-007` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-STU-008` | student, excel | PG-16, PG-34, PG-41 | GET/POST /api/courses/{id}/students; POST /api/courses/{id}/students/import; POST /api/import-jobs/{id}/confirm | students, enrollments, import_jobs | T-ROSTER |
| `FR-ASSESS-001` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-002` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-003` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-004` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-005` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-006` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-007` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-008` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-009` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-010` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-ASSESS-011` | assessment | PG-21, PG-35, PG-36, PG-37, PG-38 | GET/POST /api/courses/{id}/assessments; /api/assessments/{id}*; /api/assessments/{id}/questions; /api/assessments/{id}/choice-groups; /api/assessment-templates | assessment_config, assessments, assessment_questions, question_choice_groups | T-ASSESS |
| `FR-MARKS-001` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-002` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-003` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-004` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-005` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-006` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-007` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-008` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-009` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-010` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-MARKS-011` | marks | PG-39, PG-40 | GET/PUT/PATCH /api/assessments/{id}/marks; /api/courses/{id}/attendance | student_marks, attendance | T-MARKS |
| `FR-EXCEL-001` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-002` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-003` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-004` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-005` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-006` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-007` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-008` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-009` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-010` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-EXCEL-011` | excel, reporting | PG-41, PG-52, PG-25 | POST /api/assessments/{id}/import; POST /api/courses/{id}/students/import; POST /api/reports/export; GET /api/report-jobs/{id}* | import_jobs, export_jobs, report_snapshots | T-IMPORT |
| `FR-COMAP-001` | assessment, course | PG-38, PG-46 | GET/PUT /api/assessments/{id}/co-mappings; GET/PUT /api/courses/{id}/co-mappings | question_co_mapping, co_po_mappings | T-MAPPING |
| `FR-COMAP-002` | assessment, course | PG-38, PG-46 | GET/PUT /api/assessments/{id}/co-mappings; GET/PUT /api/courses/{id}/co-mappings | question_co_mapping, co_po_mappings | T-MAPPING |
| `FR-COMAP-003` | assessment, course | PG-38, PG-46 | GET/PUT /api/assessments/{id}/co-mappings; GET/PUT /api/courses/{id}/co-mappings | question_co_mapping, co_po_mappings | T-MAPPING |
| `FR-COMAP-004` | assessment, course | PG-38, PG-46 | GET/PUT /api/assessments/{id}/co-mappings; GET/PUT /api/courses/{id}/co-mappings | question_co_mapping, co_po_mappings | T-MAPPING |
| `FR-COMAP-005` | assessment, course | PG-38, PG-46 | GET/PUT /api/assessments/{id}/co-mappings; GET/PUT /api/courses/{id}/co-mappings | question_co_mapping, co_po_mappings | T-MAPPING |
| `FR-COMAP-006` | assessment, course | PG-38, PG-46 | GET/PUT /api/assessments/{id}/co-mappings; GET/PUT /api/courses/{id}/co-mappings | question_co_mapping, co_po_mappings | T-MAPPING |
| `FR-ATT-001` | marks | PG-40 | GET/PUT /api/courses/{id}/attendance | attendance | T-ATT |
| `FR-ATT-002` | marks | PG-40 | GET/PUT /api/courses/{id}/attendance | attendance | T-ATT |
| `FR-ATT-003` | marks | PG-40 | GET/PUT /api/courses/{id}/attendance | attendance | T-ATT |
| `FR-ATT-004` | marks | PG-40 | GET/PUT /api/courses/{id}/attendance | attendance | T-ATT |
| `FR-ATT-005` | marks | PG-40 | GET/PUT /api/courses/{id}/attendance | attendance | T-ATT |
| `FR-CALC-001` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-002` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-003` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-004` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-005` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-006` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-007` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-008` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-009` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-010` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-011` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-012` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-013` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-014` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-015` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-016` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-CALC-017` | calculation, configuration | PG-20, PG-44, PG-45 | POST/GET /api/courses/{id}/calculations; GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/po-attainment | calculation_policy_versions, calculation_runs, student_co_results, course_co_attainment, po_pso_results | T-CALC, T-PARITY |
| `FR-SURVEY-001` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-002` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-003` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-004` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-005` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-006` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-007` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-008` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-009` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-010` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-SURVEY-011` | survey | PG-22, PG-42, PG-43, PG-74 | POST /api/courses/{id}/surveys; GET/PUT /api/surveys/{id}; POST /api/surveys/{id}/responses; GET /api/surveys/{id}/analytics | survey_templates, survey_questions, survey_rating_options, survey_responses, survey_answers | T-SURVEY |
| `FR-COAT-001` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-002` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-003` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-004` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-005` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-006` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-007` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-COAT-008` | attainment | PG-44, PG-49, PG-64 | GET /api/courses/{id}/co-attainment; GET /api/courses/{id}/co-attainment/{coId}/drilldown | course_co_attainment, calculation_runs | T-COAT |
| `FR-PO-001` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-002` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-003` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-004` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-005` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-006` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-007` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-008` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-PO-009` | attainment, calculation | PG-45, PG-46 | GET /api/courses/{id}/po-attainment; GET/POST /api/co-po-mappings | co_po_mappings, po_pso_results | T-PO |
| `FR-REPORT-001` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-002` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-003` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-004` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-005` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-006` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-007` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-008` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-009` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-010` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-REPORT-011` | reporting | PG-47, PG-48, PG-49, PG-52 | GET /api/students/{id}/courses/{id}/report; POST /api/reports/export; GET /api/report-jobs/{id}*; /api/courses/{id}/report-snapshots | report_snapshots, export_jobs | T-REPORT |
| `FR-ACTION-001` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-002` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-003` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-004` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-005` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-006` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-007` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-008` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-ACTION-009` | actionplan | PG-50, PG-51 | GET/POST /api/courses/{id}/action-plans; GET/PUT /api/action-plans/{id}; /api/action-plans/{id}/actions | action_plans, action_plan_actions | T-ACTION |
| `FR-REVIEW-001` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-REVIEW-002` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-REVIEW-003` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-REVIEW-004` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-REVIEW-005` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-REVIEW-006` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-REVIEW-007` | actionplan, notification | PG-62, PG-63 | POST /api/action-plans/{id}/submit; POST /api/action-plans/{id}/review | action_plans, audit_logs, notifications | T-REVIEW |
| `FR-NOTIF-001` | notification | PG-81 | GET /api/notifications; POST /api/notifications/{id}/read | notifications | T-NOTIF |
| `FR-NOTIF-002` | notification | PG-81 | GET /api/notifications; POST /api/notifications/{id}/read | notifications | T-NOTIF |
| `FR-NOTIF-003` | notification | PG-81 | GET /api/notifications; POST /api/notifications/{id}/read | notifications | T-NOTIF |
| `FR-NOTIF-004` | notification | PG-81 | GET /api/notifications; POST /api/notifications/{id}/read | notifications | T-NOTIF |
| `FR-AUDIT-001` | audit | PG-24 | GET /api/audit-logs | audit_logs | T-AUDIT |
| `FR-AUDIT-002` | audit | PG-24 | GET /api/audit-logs | audit_logs | T-AUDIT |
| `FR-AUDIT-003` | audit | PG-24 | GET /api/audit-logs | audit_logs | T-AUDIT |
| `FR-AUDIT-004` | audit | PG-24 | GET /api/audit-logs | audit_logs | T-AUDIT |
| `FR-AUDIT-005` | audit | PG-24 | GET /api/audit-logs | audit_logs | T-AUDIT |
| `FR-ADMIN-001` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-002` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-003` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-004` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-005` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-006` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-007` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-008` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |
| `FR-ADMIN-009` | configuration, jobs, reporting | PG-20, PG-21, PG-22, PG-23, PG-25, PG-26 | GET/POST /api/calculation-policies*; GET /api/jobs*; template endpoints | calculation_policy_versions, assessment_templates, survey_templates, report_snapshots, import_jobs, export_jobs, audit_logs | T-ADMIN, T-OPS |

---

## 3. Non-Functional Requirements

| Requirement | Module | Page | API | DB | Tests |
|---|---|---|---|---|---|
| `NFR-SEC-001` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-002` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-003` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-004` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-005` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-006` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-007` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-SEC-008` | cross-cutting (auth, common, audit) | PG-24, PG-82 | All endpoints; auth + audit APIs | users, user_roles, audit_logs | T-SEC |
| `NFR-PERF-001` | jobs, reporting, marks | PG-25, PG-39, PG-52 | Calculation, import/export, job status | calculation_runs, import_jobs, export_jobs | T-PERF |
| `NFR-PERF-002` | jobs, reporting, marks | PG-25, PG-39, PG-52 | Calculation, import/export, job status | calculation_runs, import_jobs, export_jobs | T-PERF |
| `NFR-PERF-003` | jobs, reporting, marks | PG-25, PG-39, PG-52 | Calculation, import/export, job status | calculation_runs, import_jobs, export_jobs | T-PERF |
| `NFR-PERF-004` | jobs, reporting, marks | PG-25, PG-39, PG-52 | Calculation, import/export, job status | calculation_runs, import_jobs, export_jobs | T-PERF |
| `NFR-PERF-005` | jobs, reporting, marks | PG-25, PG-39, PG-52 | Calculation, import/export, job status | calculation_runs, import_jobs, export_jobs | T-PERF |
| `NFR-SCALE-001` | jobs, calculation | PG-25 | Job status/cancel; calculation trigger | calculation_runs, import_jobs, export_jobs | T-REL, T-PERF |
| `NFR-SCALE-002` | jobs, calculation | PG-25 | Job status/cancel; calculation trigger | calculation_runs, import_jobs, export_jobs | T-REL, T-PERF |
| `NFR-REL-001` | jobs, calculation | PG-25 | Job status/cancel; calculation trigger | calculation_runs, import_jobs, export_jobs | T-REL, T-PERF |
| `NFR-REL-002` | jobs, calculation | PG-25 | Job status/cancel; calculation trigger | calculation_runs, import_jobs, export_jobs | T-REL, T-PERF |
| `NFR-REL-003` | jobs, calculation | PG-25 | Job status/cancel; calculation trigger | calculation_runs, import_jobs, export_jobs | T-REL, T-PERF |
| `NFR-REL-004` | jobs, calculation | PG-25 | Job status/cancel; calculation trigger | calculation_runs, import_jobs, export_jobs | T-REL, T-PERF |
| `NFR-MAINT-001` | all modules | All implemented pages | OpenAPI contract; all endpoints | All tables (migrations) | T-UNIT, T-ARCH, T-CONTRACT |
| `NFR-MAINT-002` | all modules | All implemented pages | OpenAPI contract; all endpoints | All tables (migrations) | T-UNIT, T-ARCH, T-CONTRACT |
| `NFR-MAINT-003` | all modules | All implemented pages | OpenAPI contract; all endpoints | All tables (migrations) | T-UNIT, T-ARCH, T-CONTRACT |
| `NFR-MAINT-004` | all modules | All implemented pages | OpenAPI contract; all endpoints | All tables (migrations) | T-UNIT, T-ARCH, T-CONTRACT |
| `NFR-A11Y-001` | frontend | All implemented pages (PG-01…PG-82) | All UI-facing endpoints | n/a (presentation) | T-A11Y, T-E2E |
| `NFR-A11Y-002` | frontend | All implemented pages (PG-01…PG-82) | All UI-facing endpoints | n/a (presentation) | T-A11Y, T-E2E |
| `NFR-A11Y-003` | frontend | All implemented pages (PG-01…PG-82) | All UI-facing endpoints | n/a (presentation) | T-A11Y, T-E2E |
| `NFR-RESP-001` | frontend | All implemented pages (PG-01…PG-82) | All UI-facing endpoints | n/a (presentation) | T-A11Y, T-E2E |
| `NFR-RESP-002` | frontend | All implemented pages (PG-01…PG-82) | All UI-facing endpoints | n/a (presentation) | T-A11Y, T-E2E |
| `NFR-COMPAT-001` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-COMPAT-002` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-DATA-001` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-DATA-002` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-DATA-003` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-BACKUP-001` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-BACKUP-002` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |
| `NFR-BACKUP-003` | frontend, reporting, operations | PG-26, PG-47…PG-52 | Export and health endpoints | report_snapshots, export_jobs; backups | T-DATA, T-OPS, T-COMPAT |

---

## 4. Coverage Summary

| Category | Count | Notes |
|---|---|---|
| Functional requirements | 176 | Every ID from `02` §2 is listed above. |
| Non-functional requirements | 36 | Every ID from `02` §3 is listed above. |
| Pages referenced | 57 | PG-01…PG-82 (gaps are reserved IDs, not missing pages). |
| API areas referenced | 10 | Auth, setup, assessments, marks, calculation, reports, survey, action plan, config/audit/jobs, notifications. |
| Test suites referenced | 32 | Every suite in the registry (§5) is used by at least one requirement row. |

**Gap analysis at document level**

| Check | Result |
|---|---|
| FR with no module | 0 |
| FR with no page | 0 |
| FR with no API | 0 |
| FR with no DB table | 0 |
| FR with no test suite | 0 |
| NFR with no verification suite | 0 |
| Requirements mapped only to `[PENDING]` decisions | 32 distinct IDs (plus wildcard families) — see §6 |

> This proves **document coverage**, not implementation. Implementation coverage is measured by tests linked to requirement IDs in CI.

---

## 5. Test Suite Registry

| Suite | Scope | Primary level |
|---|---|---|
| `T-AUTH` | Login, logout, reset, session expiry, lockout | Unit + API |
| `T-AUTHZ` | Role/scope matrix, IDOR | API + integration |
| `T-INST` | Institution, department, year, semester, section | Unit + integration |
| `T-COURSE` | Course, CO/PO/PSO, faculty, lifecycle | Unit + integration |
| `T-ROSTER` | Student master, import, enrolment, reconciliation | Integration + API |
| `T-ASSESS` | Assessment structure, questions, choice groups, lifecycle | Unit + API |
| `T-MARKS` | Marks grid, validation, locking, concurrency | Unit + API + E2E |
| `T-IMPORT` | Roster/marks/mapping import, preview, rollback | Integration |
| `T-MAPPING` | Question→CO and CO→PO/PSO mapping, versioning | Unit + API |
| `T-ATT` | Attendance counts and derived percentage | Unit + API |
| `T-CALC` | Every formula branch and boundary | Unit |
| `T-PARITY` | Reference dataset vs approved workbook | Integration (golden) |
| `T-SURVEY` | Survey build, window, response, anonymity, analytics | API + integration |
| `T-COAT` | CO dashboard, drill-down, averages, snapshots | API + E2E |
| `T-PO` | PO/PSO contribution, weighted sums, grades | Unit + API |
| `T-REPORT` | Report content, metadata, snapshots, exports | Integration + E2E |
| `T-ACTION` | Gap detection, drafts, plan editing, follow-up | Unit + API |
| `T-REVIEW` | Submit/review state machine, separation of duties | API + E2E |
| `T-NOTIF` | In-app notifications, read state, dedupe | API |
| `T-AUDIT` | Audit completeness, search, immutability | Integration |
| `T-ADMIN` | Policy/template/config admin, impact preview | API + E2E |
| `T-SEC` | OWASP checks, uploads, injection, headers | Security |
| `T-PERF` | Marks, calculation, export, list latency | Performance |
| `T-REL` | Determinism, idempotency, failure recovery | Integration |
| `T-ARCH` | Module boundaries, cycle prevention | Architecture |
| `T-CONTRACT` | OpenAPI schema validation | Contract |
| `T-A11Y` | WCAG 2.1 AA, keyboard, contrast | Accessibility |
| `T-DATA` | Constraints, decimals, migrations | Integration |
| `T-OPS` | Backup/restore, health, jobs | Operational |
| `T-COMPAT` | Browser and file-format compatibility | Manual + E2E |
| `T-E2E` | Critical end-to-end journeys | E2E |
| `T-UNIT` | Domain invariants and validators | Unit |

---

## 6. Requirements Gated by Open Decisions

These requirements cannot reach "done" until the linked decision is APPROVED. They remain in the matrix but are marked blocked.

| Requirement(s) | Open decision | Effect if unresolved |
|---|---|---|
| `FR-STU-002`, `FR-STU-003`, `FR-STU-007`, `FR-STU-008` | OQ-01 roster; OQ-16 USN uniqueness | Official cohort/unique key unknown |
| `FR-EXCEL-004`, `FR-CALC-001`, `FR-CALC-012` | OQ-02 `#REF!` cells | Parity dataset invalid |
| `FR-COURSE-004`, `FR-CALC-004`, `FR-CALC-010` | OQ-03 CO count | CO set/average wrong |
| `FR-SURVEY-009`, `FR-CALC-008` | OQ-04 Q6 rule | Indirect attainment wrong |
| `FR-CALC-006`, `FR-CALC-007` | OQ-05 summative source | Direct/final CO wrong |
| `FR-SURVEY-002`, `FR-CALC-008` | OQ-06 CES→CO mapping | Indirect CO undefined |
| `FR-PO-008`, `FR-PO-009` | OQ-07 PO/PSO combined/avg weight | PO grade wrong |
| `FR-MARKS-005`, `FR-CALC-015` | OQ-08 missing-mark policy | Every percentage affected |
| `FR-ADMIN-002`, `FR-CALC-002` | OQ-09 policy governance | Activation process undefined |
| `FR-INST-003` | OQ-10 branch | Model/page not implemented |
| `FR-AUTH-001`, student flows | OQ-11 student scope; OQ-17 SSO | Auth/student pages may be out of scope |
| `FR-ASSESS-004`, `FR-ASSESS-005`, `FR-CALC-003` | OQ-12 CIE-II/III maxima | Template validation incomplete |
| `FR-CALC-006`, `FR-CALC-007` | OQ-13 summative level scope | CO-level summative wrong |
| `FR-REVIEW-*`, `FR-REPORT-*` | OQ-14 approval/locking | Which reports need sign-off |
| `FR-SURVEY-006`, `FR-SURVEY-007` | OQ-15 anonymity vs duplicates | Survey design conflict |
| `FR-ADMIN-001`, `FR-ADMIN-008`, `FR-ADMIN-009` | OQ-18 hosting | Deployment design |
| `FR-ASSESS-006`, `FR-CALC-003` | OQ-19 assignments contribution | CIE/CO totals |
| `FR-PO-004`, `FR-PO-005`, `FR-PO-008`, `FR-PO-009` | OQ-20 PO/PSO direct/indirect weights | PO/PSO grade ambiguous |
| `FR-COURSE-003` | OQ-21 co-teaching | Faculty ownership/access unclear |
| `FR-MARKS-009`, `FR-REPORT-*` | OQ-22 HOD access to individual marks | Privacy scope unclear |
| `FR-MARKS-006` | OQ-23 autosave vs explicit save | Grid concurrency UX unclear |
| `FR-ATT-005` | OQ-24 per-session attendance | Attendance model scope |
| `FR-SURVEY-008`, `FR-SURVEY-011` | OQ-25 minimum survey response rate | Indirect validity threshold unknown |
| `FR-CALC-010` | OQ-26 blank CO averages | Averages may be wrong |
| `FR-CALC-009`, `FR-MARKS-010`, `FR-ATT-002` | OQ-27 attendance contribution | Attainment inputs ambiguous |

---

## 7. Cross-Document Consistency Checks

Run before each release and after any documentation change.

| Check | Method | Expected |
|---|---|---|
| Every `FR-*` in `02` appears here | Automated diff of IDs | 0 missing |
| Every `NFR-*` in `02` appears here | Automated diff of IDs | 0 missing |
| Every page ID here exists in `04` | ID set comparison | 0 unknown |
| Every endpoint here exists in `10` | Path prefix comparison | 0 unknown |
| Every table here exists in `09` | Table name comparison | 0 unknown |
| Every test suite here exists in `12` | Suite registry comparison | 0 unknown |
| No requirement has two conflicting owners | Manual review | 0 conflicts |
| Pending decisions are linked | OQ cross-check | All formula-affecting FRs linked |

**Known documentation gaps to resolve in Phase 1**

| Gap | Action |
|---|---|
| `docs/api/openapi.yaml` | Generated from `/v3/api-docs.yaml` covering Phase 1 & Phase 2 endpoints (`OpenApiSmokeTest`) |
| Exact endpoint-to-page mapping is representative | Refine when page specs are implemented |
| Notification endpoints were not in spec §19 | Added as `[+]`; confirm with product owner |
| Some pages share capabilities (e.g., PG-18/PG-32) | Keep page IDs stable; document read-only variants |

---

## 8. Change Control

- Adding a requirement: append to `02`, add a row here, link module/page/API/DB/test.
- Removing a requirement: mark deprecated in `02`; do not delete the ID; update this matrix.
- Renaming a page/table/endpoint: update every reference and this matrix in the same PR.
- New decision: add an ADR and update §6.
- Every PR that changes behaviour updates the relevant row(s).

---

## 9. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial matrix: all FR/NFR IDs mapped to module, page, API, DB, and test suite; coverage summary, suite registry, decision gates, consistency checks. |
| 1.1 | 2026-12-15 | Updated Phase 1 backend traceability for `password_reset_tokens` (`V15`), `PATCH /api/me`, `/api/users/import`, and generated `docs/api/openapi.yaml`. |
| 1.2 | 2026-12-16 | Updated Phase 2 backend traceability for `assessment` (`assessment_config`, `assessments`, choice groups, questions, CO mappings), `course` CO→PO/PSO matrix, `marks` grid & attendance, `excel` marks import/export, and regenerated `docs/api/openapi.yaml`. |

**Related documents:** [02 Requirements](02-REQUIREMENTS.md) · [04 Pages](04-PAGE-STRUCTURE.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [10 API](10-API-DOCUMENTATION.md) · [12 Testing](12-TESTING-STRATEGY.md)
