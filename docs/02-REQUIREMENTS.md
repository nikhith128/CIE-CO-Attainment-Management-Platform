# 02 — Requirements

> **Document ID:** DOC-02
> **Status:** Baseline v1.0 — 2026-12-06
> **Sources:** Official specification PDF §2, §4–§6, §8–§27. Repository README.
> **Related:** [03 Roles](03-USER-ROLES-AND-PERMISSIONS.md) · [04 Pages](04-PAGE-STRUCTURE.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)

---

## 1. How to Read This Document

- **Requirement ID** is stable. Never renumber; deprecate instead.
- **Priority** uses MoSCoW:
  - **Must** — release blocker.
  - **Should** — required for a complete first release but can slip one iteration with approval.
  - **Could** — desirable; scheduled only if capacity allows.
- **Source** — every module heading cites the specification section. Requirements marked `[PENDING]` are **not** confirmed academic rules.
- **Acceptance criteria** are written to be testable. Test IDs live in [12 — Testing Strategy](12-TESTING-STRATEGY.md).
- **Roles** are abbreviated: `ADMIN`, `FACULTY`, `HOD`, `STUDENT`.

> **Integrity rule:** this document does not add academic rules. Where the master project brief asks for something the specification does not define (for example, branches), the requirement is marked `[PENDING]` or `[PROPOSED]` and appears in §8 Open Questions.

---

## 2. Functional Requirements

### 2.1 Authentication and Account Access

*Source: spec §5.1, §21.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-AUTH-001 | Users authenticate with institutional credentials (SSO where available) or a secure username/password. Invalid credentials return a generic failure without revealing which field was wrong. | Must | All | Valid active user reaches role-appropriate landing page; invalid credentials are rejected; inactive users cannot log in. |
| FR-AUTH-002 | Users can log out; sessions/tokens expire after a configured idle and absolute period. | Must | All | Logout invalidates the session; expired sessions redirect to login with a safe return path. |
| FR-AUTH-003 | Users can request a password reset through a verified channel and set a new password meeting policy. | Must | All | Reset token is single-use and time-limited; old password no longer works; event is audited. |
| FR-AUTH-004 | Optional multi-factor authentication can be enabled per institution or user. | Should | All | When enabled, login requires a second factor; disabling requires authorization. |
| FR-AUTH-005 | Users can view and update their profile (name, contact, password) subject to policy. | Should | All | Changes persist; email/identity changes require verification; password change requires current password. |
| FR-AUTH-006 | Every non-public endpoint enforces role and scope authorization server-side. | Must | All | Missing permission returns `403`; unauthenticated returns `401`; no endpoint relies on hidden UI. |
| FR-AUTH-007 | Repeated failed logins are rate-limited or locked temporarily. | Should | All | Threshold and lockout duration are configurable; lockout is audited; legitimate reset path exists. |
| FR-AUTH-008 | Authentication events (success, failure, logout, reset, MFA change) are audited. | Must | ADMIN | Audit record contains actor (or attempted identifier), time, IP, user agent, result. |

### 2.2 Institution and Academic Structure

*Source: spec §2, §5.2–5.3, §8.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-INST-001 | Administrators maintain an institution profile (name, code, address, logo, timezone). | Must | ADMIN | Profile saves with validation; code is unique; branding appears on reports when configured. |
| FR-INST-002 | Administrators create, update, deactivate, and list departments with unique codes. | Must | ADMIN | Duplicate department code is rejected; department with active courses cannot be hard-deleted. |
| FR-INST-003 | Administrators can maintain branches as an optional organizational level. `[PENDING]` — the specification names departments but not branches; the relationship (branch above, below, or equal to department) is unconfirmed. | Could | ADMIN | **Do not implement until OQ-10 is approved.** When approved: branch CRUD with unique code and explicit parent relationship. |
| FR-INST-004 | Administrators maintain academic years with label, start date, end date, and active flag. | Must | ADMIN | Overlapping active years are rejected or warned per policy; exactly one active year per institution at a time. |
| FR-INST-005 | Administrators define semesters within an academic year (number, label, dates). | Must | ADMIN | Semester numbers are unique within a year; dates fall inside the academic year. |
| FR-INST-006 | Administrators maintain sections per department (name/code). | Must | ADMIN | Section code is unique within department; cannot delete a section with enrolled courses. |
| FR-INST-007 | Administrators select the active academic term used as the default context. | Should | ADMIN | Active term is reflected in dashboards and creation forms; change is audited. |
| FR-INST-008 | The system validates date ordering and term integrity. | Should | ADMIN | End date before start date is rejected with a field-level error. |

### 2.3 User and Role Management

*Source: spec §4, §5.1, §8, §21.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-USER-001 | Administrators create, view, update, and deactivate users with name, email/identifier, department, and status. | Must | ADMIN | Duplicate email/identifier within institution is rejected; user can be deactivated without deleting history. |
| FR-USER-002 | Administrators assign one or more roles to a user. | Must | ADMIN | Role changes take effect on next authorization check; changes are audited. |
| FR-USER-003 | Administrators assign scopes (institution, department, course, self) to roles. | Must | ADMIN | A faculty user without a course scope cannot access any course; HOD scope is department-limited. |
| FR-USER-004 | Administrators deactivate/reactivate users; deactivation blocks login but preserves records. | Must | ADMIN | Deactivated user cannot authenticate; historical marks remain attributed. |
| FR-USER-005 | User list supports search, filter by role/department/status, sorting, and pagination. | Should | ADMIN | Search by name/email returns matching users with correct pagination metadata. |
| FR-USER-006 | Administrators can bulk-import users from a validated template. | Could | ADMIN | Import preview shows errors; failed import rolls back; duplicate emails are reported. |
| FR-USER-007 | The system prevents removal or deactivation of the last active system administrator. | Must | ADMIN | Attempt returns a business-rule error and leaves the account active. |
| FR-USER-008 | Administrators can trigger a password reset for a user without viewing the password. | Should | ADMIN | Reset action is audited; no plaintext password is displayed or stored. |

### 2.4 Course and Course Outcome Management

*Source: spec §5.3, §5.7, §8, §10, §18.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-COURSE-001 | Faculty/Admin create and maintain courses with code, title, department, credits, academic year, semester, and section. | Must | ADMIN, FACULTY | Course code unique per institution/term/section; required fields validated. |
| FR-COURSE-002 | A course record identifies its offering context (academic year, semester, section) so results are reproducible. | Must | ADMIN, FACULTY | Same catalog code in a different term creates a distinct offering with independent results. |
| FR-COURSE-003 | Administrators assign one or more faculty to a course, with a primary faculty designation. | Must | ADMIN | Faculty sees only assigned courses; reassignment is audited; at least one primary faculty required before publish. |
| FR-COURSE-004 | Faculty define course outcomes (CO1–CO<sub>n</sub>) with code, description, and order; count is configurable (observed 5 or 6). | Must | FACULTY | CO codes unique within course; count changes are versioned/audited; existing mappings preserved or explicitly migrated. |
| FR-COURSE-005 | Administrators/faculty maintain programme outcomes (PO1–PO12 observed) with code, description, and order. | Must | ADMIN | PO codes unique; PO list is available to all courses in the institution. |
| FR-COURSE-006 | Administrators/faculty maintain programme-specific outcomes (PSO1–PSO3 observed), institution/course specific. | Must | ADMIN | PSO codes unique in scope; descriptions editable before mapping approval. |
| FR-COURSE-007 | Faculty maintain the CO→PO/PSO mapping matrix with strengths 0–3. | Must | FACULTY | Strength outside 0–3 is rejected; matrix saves atomically; changes are versioned and audited. |
| FR-COURSE-008 | Courses have a lifecycle status (draft, active, locked, archived) and completion indicators. | Should | FACULTY, ADMIN | Status transitions are validated; archived courses are read-only. |
| FR-COURSE-009 | Course-level settings may override institution defaults only within approved policy bounds. | Should | FACULTY | Out-of-range values are blocked; overrides are visible and audited. |
| FR-COURSE-010 | Faculty can copy course structure (COs, assessments, mappings) from a previous offering without copying student data or results. | Could | FACULTY | Copy preview lists what will be copied; new course has no marks/enrolments. |

### 2.5 Student Roster and Enrolment

*Source: spec §5.4, §8, §9.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-STU-001 | Administrators/faculty create and maintain student records (USN, name, department, programme, status, optional email). | Must | ADMIN, FACULTY | Required fields validated; student visible in roster and search. |
| FR-STU-002 | USN is the unique student identifier; matching never uses row position or name. | Must | All | Duplicate USN is rejected; normalization (trim/case/whitespace) is applied consistently. |
| FR-STU-003 | Faculty import a roster from the official template with a preview and error report. | Must | FACULTY | Preview shows recognized rows, duplicates, and invalid rows; import is transactional. |
| FR-STU-004 | Faculty enroll/unenroll students in a course; enrolment status is tracked. | Must | FACULTY | Enrolment is unique per student+course; unenrolment preserves historical marks with an audited status. |
| FR-STU-005 | Roster changes are audited with before/after values. | Must | FACULTY, ADMIN | Add/remove/status change records actor, time, and reason (when supplied). |
| FR-STU-006 | Students can be active or inactive; inactive students are excluded from new assessment entry but retained in history. | Should | FACULTY | Inactive student cannot receive new marks; existing results remain viewable. |
| FR-STU-007 | Duplicate detection warns on matching USN and similar names; USN duplicates block import. | Must | FACULTY | USN duplicate blocks commit; name similarity is a warning, not a hard block. |
| FR-STU-008 | A roster reconciliation view compares cohort lists across assessments/terms. | Must | FACULTY, HOD | Differences are listed by USN; user can export the reconciliation report. |

### 2.6 Assessment Configuration

*Source: spec §5.5, §5.7, §10, §18.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-ASSESS-001 | Faculty create assessments with name, type, date, maximum marks, category, and weight. | Must | FACULTY | Required fields validated; weight within allowed range; assessment appears in the course workspace. |
| FR-ASSESS-002 | Supported types include CIE-I, CIE-II, CIE-III, formative, summative, assignment, and configured types. | Must | FACULTY | Type drives available configuration without hard-coding one course's layout. |
| FR-ASSESS-003 | Faculty configure questions and sub-questions with labels, sequence, and maximum marks. | Must | FACULTY | Duplicate labels rejected; maximum marks > 0; structure can be reordered. |
| FR-ASSESS-004 | Faculty configure choice groups (options/bundles) and selection rules: best-of, mandatory, all, or custom. | Must | FACULTY | Group sums match the configured rule; invalid group membership rejected; rule is stored with the assessment. |
| FR-ASSESS-005 | Maximum marks are configured per question and validated against the assessment total. | Must | FACULTY | Sum/derived total is displayed; mismatch with declared total requires explicit confirmation. |
| FR-ASSESS-006 | Assessment components (assignments A1–A5 in the observed workbook) are modelled as data, not hard-coded columns. | Should | FACULTY | Each component has name, CO, max marks, obtained marks; adding/removing a component does not require code change. |
| FR-ASSESS-007 | Assessments support publish, lock, and unlock controls with authorization and audit. | Must | FACULTY, ADMIN | Publish makes the assessment visible to entry; lock blocks edits; unlock requires elevated permission and reason. |
| FR-ASSESS-008 | Administrators maintain reusable assessment templates (e.g., CIE-I/II/III structures). | Should | ADMIN | Template instantiates questions/groups/maxima without copying marks. |
| FR-ASSESS-009 | Assessments have a lifecycle status: draft → published → locked → calculated → submitted → approved/returned. | Must | FACULTY, HOD | Invalid transitions are rejected; status history is retained. |
| FR-ASSESS-010 | The system validates assessment structure before publish (questions, maxima, mappings, choice groups). | Must | FACULTY | Publish is blocked with actionable errors when validation fails. |
| FR-ASSESS-011 | Faculty can view choice-group maxima and the derived total before entering marks. | Should | FACULTY | UI shows group options, maxima, and total; calculation preview matches engine rules. |

### 2.7 Marks Entry and Attendance

*Source: spec §5.6, §5.8, §11, §20.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-MARKS-001 | Faculty enter marks in a spreadsheet-like grid with students as rows and questions as columns. | Must | FACULTY | Grid loads the enrolled roster; cells accept numeric input; totals preview updates. |
| FR-MARKS-002 | Faculty can paste a rectangular block from Excel into the grid with preview and validation. | Must | FACULTY | Paste maps by visible rows/columns; out-of-range values are flagged before save. |
| FR-MARKS-003 | Grid supports keyboard navigation, copy/paste, row/column selection, and undo/revert where feasible. | Should | FACULTY | Keyboard-only entry works for a full row; undo reverts the last unsaved edit. |
| FR-MARKS-004 | Marks are validated as numeric, non-negative, and not exceeding the question maximum. | Must | FACULTY | Invalid value shows inline error and blocks save for that cell. |
| FR-MARKS-005 | The system distinguishes not-entered, absent, withheld, exempt, and zero. | Must | FACULTY | Each state is visually and semantically distinct; stored as a status, not a sentinel mark. **Denominator impact is `[PENDING]` OQ-08.** |
| FR-MARKS-006 | Grid supports explicit save and/or autosave with visible dirty/saved state. | Must | FACULTY | Unsaved changes are indicated; save confirmation shows timestamp; no silent overwrite. |
| FR-MARKS-007 | Marks can be submitted and locked; locked marks are read-only until an audited unlock. | Must | FACULTY | Submit validates completeness; lock prevents edits; unlock requires permission and reason. |
| FR-MARKS-008 | Concurrent edits are detected and resolved without lost updates. | Should | FACULTY | Stale write returns a conflict with the current values; user can reload/merge. |
| FR-MARKS-009 | Each mark records its entry source (manual/import), entering user, and timestamps. | Must | FACULTY | Mark detail shows source and last editor; import marks are distinguishable. |
| FR-MARKS-010 | Faculty record classes conducted and attended per student; percentage is system-derived. | Must | FACULTY | Attended > conducted is rejected; percentage matches formula; zero conducted is handled safely. |
| FR-MARKS-011 | Every marks/attendance change is audited with before/after values. | Must | All | Audit log shows old and new value, actor, time, and assessment. |

### 2.8 Excel Import and Export

*Source: spec §9, §19, §23.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-EXCEL-001 | The system generates official roster and marks templates in `.xlsx` format. | Must | FACULTY, ADMIN | Template opens in Excel; headers and validation match the documented layout. |
| FR-EXCEL-002 | Roster import validates workbook structure, columns, USNs, duplicates, and required fields. | Must | FACULTY | Invalid layout is rejected with a clear message; valid rows are previewed. |
| FR-EXCEL-003 | Marks import validates student matching, assessment/question matching, numeric range, and missing mappings. | Must | FACULTY | Import preview lists row-level errors; user must confirm before commit. |
| FR-EXCEL-004 | Legacy workbook import (e.g., `1BCS302-OOPJ.xlsx`) is supported subject to sheet mapping and validation. | Should | FACULTY | Recognized sheets/columns are mapped; unsupported layouts are rejected; source metadata stored. |
| FR-EXCEL-005 | CO/PO/PSO mapping templates can be imported and exported. | Should | FACULTY | Mapping strengths 0–3 validated; unknown CO/PO rejected. |
| FR-EXCEL-006 | Import reports distinguish blocking errors from warnings. | Must | FACULTY | Summary lists errors with sheet/row/column and reason; warnings do not block commit. |
| FR-EXCEL-007 | Imports are transactional; a failure leaves no partial data. | Must | FACULTY | Forced mid-import failure results in zero persisted rows. |
| FR-EXCEL-008 | Large imports/exports run asynchronously and expose job status. | Should | FACULTY, ADMIN | Job progresses through queued/running/succeeded/failed; result is downloadable. |
| FR-EXCEL-009 | Reports export to PDF, XLSX, CSV, and print-friendly HTML where specified. | Must | FACULTY, HOD | Export contains correct metadata and calculation version; file opens without repair. |
| FR-EXCEL-010 | Exports protect against formula injection. | Must | All | Values beginning with `=`, `+`, `-`, `@` are neutralized in CSV/XLSX exports. |
| FR-EXCEL-011 | Imported files retain metadata (name, checksum, uploader, timestamp, source sheet). | Must | ADMIN | Metadata is viewable and linked to the import job. |

### 2.9 CO Mapping

*Source: spec §5.7, §12, §18.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-COMAP-001 | Faculty map each question/sub-question to a CO. | Must | FACULTY | Mapping saves per question; unmapped questions are listed. |
| FR-COMAP-002 | Multiple CO mapping is allowed only when institution/course policy permits. | Should | FACULTY | When disabled, a second CO is rejected; when enabled, weights/shares are explicit. |
| FR-COMAP-003 | The system detects and blocks publish when required mappings are missing. | Must | FACULTY | Publish shows unmapped questions and cannot proceed until resolved or explicitly waived per policy. |
| FR-COMAP-004 | Mapping coverage shows mapped maximum marks versus total maximum marks. | Must | FACULTY | Coverage percentage and uncovered marks are displayed. |
| FR-COMAP-005 | Mapping changes are versioned with history. | Must | FACULTY, HOD | Each change records before/after, actor, time; previous versions are viewable. |
| FR-COMAP-006 | The mapping screen validates CO existence, max marks, and question coverage before save. | Should | FACULTY | Invalid mapping returns field-level errors; valid mapping persists atomically. |

### 2.10 Attendance

*Source: spec §5.8, §11.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-ATT-001 | Faculty record classes conducted and classes attended per student per course. | Must | FACULTY | Values are integers ≥ 0; saved per student. |
| FR-ATT-002 | Attendance percentage is derived by the system, never entered directly. | Must | FACULTY | Percentage = attended / conducted × 100, displayed to 2 decimals. |
| FR-ATT-003 | Attended cannot exceed conducted. | Must | FACULTY | Invalid combination is rejected inline and on save. |
| FR-ATT-004 | Division-by-zero and missing attendance are handled without errors. | Must | FACULTY | Conducted = 0 yields a safe empty/N/A state, not infinity or `#DIV/0!`. |
| FR-ATT-005 | Optional per-session attendance can be added in a later phase. | Could | FACULTY | Only built if scheduled; aggregate counts remain the source for attainment. |

### 2.11 Calculation Engine

*Source: spec §11–§20, §23.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-CALC-001 | The platform computes all academic results in a deterministic server-side engine. | Must | SYSTEM | Identical inputs + policy version produce identical outputs across runs. |
| FR-CALC-002 | Calculation configuration is versioned with effective dates and approval. | Must | ADMIN | A run stores the exact policy version used; old runs remain reproducible. |
| FR-CALC-003 | The engine computes CIE-I/II/III totals using the configured best-of group rules. | Must | FACULTY | Totals match approved reference values for all choice combinations. |
| FR-CALC-004 | The engine computes student CO earned marks, maximum marks, and percentage. | Must | FACULTY | Outputs match approved reference dataset; denominator rule follows approved policy. |
| FR-CALC-005 | The engine computes formative attainment per CO. | Must | FACULTY | Percentage and level match threshold tests including 49.99/50/59.99/60/69.99/70. |
| FR-CALC-006 | The engine computes summative attainment. | Must | FACULTY | Target marks, count, percentage, and level match approved formula. |
| FR-CALC-007 | The engine computes direct CO attainment from formative and summative. | Must | FACULTY | `0.50 × formative + 0.50 × summative` for current policy; configurable by version. |
| FR-CALC-008 | The engine computes indirect CO attainment from the CES. | Must | FACULTY | Uses approved survey rule and mapping; Q6 behaviour follows the approved decision. |
| FR-CALC-009 | The engine computes final CO attainment. | Must | FACULTY | `ROUNDUP(0.90 × direct + 0.10 × indirect, 2)` for current policy. |
| FR-CALC-010 | The engine computes CO averages with documented blank handling. | Must | FACULTY | Average row matches approved rule; blank COs handled as approved. |
| FR-CALC-011 | The engine computes PO/PSO direct and indirect attainment. | Must | FACULTY | Weighted sums, maxima, percentages, and grades match approved reference tests. |
| FR-CALC-012 | Every output includes a calculation trace. | Must | FACULTY | Trace shows inputs, denominator, threshold, count, result, and policy version; UI drills down to evidence. |
| FR-CALC-013 | Defined events trigger recalculation or a stale-result flag. | Must | SYSTEM | Marks, mapping, structure, enrolment, survey, threshold, or policy changes mark results stale and trigger/queue recalculation. |
| FR-CALC-014 | All rounding follows Excel `ROUNDUP` semantics at documented scale. | Must | SYSTEM | Boundary vectors (e.g., 33.333… → 33.34) pass; `HALF_UP` is not used. |
| FR-CALC-015 | Missing/absent/withheld/exempt/zero treatment is applied per approved policy. | Must | SYSTEM | **`[PENDING]` OQ-08.** Tests cover each state once approved; no sentinel coercion. |
| FR-CALC-016 | Large calculation runs execute asynchronously with status. | Should | SYSTEM | Job status is visible; failure leaves prior approved results intact. |
| FR-CALC-017 | Calculation runs are immutable; recalculation creates a new run and preserves history. | Must | SYSTEM | Historical run outputs and snapshots cannot be edited. |

### 2.12 Course End Survey (CES)

*Source: spec §5.11, §14, §21.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-SURVEY-001 | Faculty build a course-end survey with questions, order, required flag, and rating scale. | Must | FACULTY | Survey saves as draft; questions reorder; rating values validated. |
| FR-SURVEY-002 | Survey questions can be associated with the course and, where approved, a CO. | Must | FACULTY | Association is stored; unmapped questions are visible. **CO mapping rule is `[PENDING]` OQ-06.** |
| FR-SURVEY-003 | Surveys have an open/close window and publish/close controls. | Must | FACULTY | Responses rejected outside the window; publish/close is audited. |
| FR-SURVEY-004 | Rating scale is configurable (observed: 0 Zero/No Ability … 4 Four/High Ability). | Must | FACULTY, ADMIN | Five-point scale is the default; labels/values validated and versioned. |
| FR-SURVEY-005 | Students submit one response per survey within the window. | Must | STUDENT | Submission succeeds once; duplicate blocked; validation prevents out-of-range ratings. |
| FR-SURVEY-006 | Survey anonymity is configurable; anonymous responses cannot be linked to identity. | Must | ADMIN, FACULTY | Anonymous mode stores no respondent identity; duplicate control uses a non-identifying token. |
| FR-SURVEY-007 | Duplicate-response controls work for authenticated and anonymous modes. | Must | FACULTY | Second submission is rejected or replaces per policy; no identity leak in anonymous mode. |
| FR-SURVEY-008 | Analytics show response count, response rate, rating distribution, percentages, and indirect attainment level. | Must | FACULTY | Values match approved formulas; empty surveys show a safe empty state. |
| FR-SURVEY-009 | The CES Q6 aggregation rule is implemented exactly as approved. | Must | SYSTEM | **`[PENDING]` OQ-04.** Default observed formula excludes categories 0–1; do not ship unapproved. |
| FR-SURVEY-010 | Survey results and analytics can be exported. | Should | FACULTY | Export includes response count, distribution, percentages, and rule version. |
| FR-SURVEY-011 | Response-rate calculation is visible and consistent. | Should | FACULTY | Denominator (eligible students) is displayed; rate matches count/denominator. |

### 2.13 CO Attainment

*Source: spec §5.10, §15, §24.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-COAT-001 | A course CO attainment dashboard shows all COs with formative, summative, direct, indirect, and final values. | Must | FACULTY, HOD | Values match the latest approved calculation run; version/timestamp visible. |
| FR-COAT-002 | Direct, indirect, and final values are displayed separately with their levels/percentages as applicable. | Must | FACULTY, HOD | Labels clarify units (level vs percent); no unit confusion. |
| FR-COAT-003 | Results are compared against configured targets. | Must | FACULTY, HOD | Target status (met/below) is displayed with the target value. |
| FR-COAT-004 | Users can drill down from a CO to student/question evidence. | Must | FACULTY | Drill-down lists contributing students and marks; counts reconcile to the aggregate. |
| FR-COAT-005 | Weak COs are identified automatically. | Must | FACULTY, HOD | COs below target are flagged with the gap. |
| FR-COAT-006 | Dashboard supports academic year, semester, section, and assessment filters. | Should | FACULTY, HOD | Filters update values and preserve the selected context in the URL. |
| FR-COAT-007 | Attainment results are stored as immutable calculation snapshots. | Must | SYSTEM | Viewing historical runs reproduces the values at that time. |
| FR-COAT-008 | A course average row/summary is shown. | Must | FACULTY, HOD | Average uses the approved `ROUNDUP(AVERAGE, 2)` rule and blank handling. |

### 2.14 PO/PSO Attainment

*Source: spec §5.12, §16.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-PO-001 | The system maintains a CO→PO/PSO mapping matrix with strengths 0–3. | Must | FACULTY | Matrix renders COs × POs/PSOs; 0 means no mapping; values outside 0–3 rejected. |
| FR-PO-002 | Mapping strength is validated and versioned. | Must | FACULTY | Invalid value rejected; edits record before/after and version. |
| FR-PO-003 | Direct PO/PSO attainment is computed from CO attainment and mapping strengths. | Must | FACULTY | Matches approved reference tests for strengths 0–3. |
| FR-PO-004 | Indirect PO/PSO attainment is computed from the indirect CO/survey evidence. | Must | FACULTY | Matches approved reference tests; direct and indirect remain separate. |
| FR-PO-005 | Weighted sum, maximum weight, percentage, and attained grade are displayed. | Must | FACULTY, HOD | Values reconcile; zero maximum weight yields a safe empty/0 state. |
| FR-PO-006 | Mapping edits retain history. | Must | FACULTY, HOD | Prior versions are viewable and attributable. |
| FR-PO-007 | PO/PSO results can be exported. | Must | FACULTY, HOD | Export includes matrix, contributions, sums, maxima, percentages, grades, version. |
| FR-PO-008 | A combined final PO/PSO grade is produced only if approved. | Must | FACULTY | **`[PENDING]` OQ-07.** Do not invent a combined formula. |
| FR-PO-009 | Average mapping weight used in the grade formula is computed per approved definition. | Must | SYSTEM | **`[PENDING]` OQ-07.** The definition (mapped COs vs all COs) is displayed and versioned once approved. |

### 2.15 Reports and Export Center

*Source: spec §5.15, §24.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-REPORT-001 | Individual student performance report shows identity, course, assessments, question marks, attendance, CO earned/max/percent/level, weak COs, timestamp/version. | Must | FACULTY, STUDENT | Report values match calculation outputs; PDF/XLSX export preserves layout. |
| FR-REPORT-002 | CIE assessment report shows metadata, student marks, totals, attendance, choice-group breakdown, CO mapping, and summary statistics. | Must | FACULTY | Totals match approved reference tests; breakdown explains best-of selection. |
| FR-REPORT-003 | CO attainment report shows COs, formative, summative, direct, indirect, final, average, weight notes, target status, approval fields. | Must | FACULTY, HOD | Matches dashboard values; includes calculation version. |
| FR-REPORT-004 | CO summary dashboard shows bars/heatmap, student count, target, % meeting target, distributions, weak COs, drill-down. | Must | FACULTY, HOD | Charts reconcile to tabular data. |
| FR-REPORT-005 | PO/PSO report shows matrix, contributions, sums, maxima, percentages, grades, and approval fields. | Must | FACULTY, HOD | Matches calculation outputs; export complete. |
| FR-REPORT-006 | CES report shows per-question rating counts, percentage distribution, response rate, indirect attainment, level, and rule note. | Must | FACULTY | Q6 rule is explicitly labelled once approved. |
| FR-REPORT-007 | Action plan report shows target, attainment, gap, observation, action, owner, due date, status, action taken, change observed. | Must | FACULTY, HOD | Matches saved plan; previous-cycle comparison shown when available. |
| FR-REPORT-008 | Export center allows selecting report, scope (course/assessment/student), and format. | Must | FACULTY, HOD | Export job is queued, status visible, download works, metadata correct. |
| FR-REPORT-009 | Every report carries course metadata, academic term, generated timestamp, calculation/policy version, and page numbering. | Must | SYSTEM | Metadata is visible in the generated artefact; version is not blank. |
| FR-REPORT-010 | Generated reports are stored as immutable snapshots. | Must | SYSTEM | Re-download returns the same content; regeneration creates a new snapshot. |
| FR-REPORT-011 | Report templates support institution branding and configurable sections. | Should | ADMIN | Logo/name/approval fields appear when configured; template version is recorded. |

### 2.16 Action Plans

*Source: spec §5.13, §17, §25.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-ACTION-001 | The system identifies CO/PO/PSO values below target and computes the gap. | Must | SYSTEM | Gap = target − observed with units displayed; only approved comparisons are used. |
| FR-ACTION-002 | The system drafts an observation grounded in measured evidence. | Must | SYSTEM | Draft cites the CO/PO, target, attainment, and supporting question/topic evidence. |
| FR-ACTION-003 | The system suggests possible interventions. | Should | SYSTEM | Suggestions are editable, evidence-based, and never auto-finalized. |
| FR-ACTION-004 | Faculty edit, approve, and submit the action plan. | Must | FACULTY | Edits persist; submission requires required fields; audit recorded. |
| FR-ACTION-005 | Actions have an owner, due date, status, and progress tracking. | Must | FACULTY, HOD | Status transitions are validated; overdue actions are identifiable. |
| FR-ACTION-006 | Previous-cycle actions and outcomes are retained and reusable. | Should | FACULTY | Prior actions can be referenced without copying stale attainment values. |
| FR-ACTION-007 | Action effectiveness is recorded in the next cycle. | Should | FACULTY | Change observed and next-cycle attainment can be compared. |
| FR-ACTION-008 | AI-generated text, if enabled, remains draft-only and traceable. | Must | SYSTEM | Model/prompt metadata stored; faculty approval required; no auto-submit. |
| FR-ACTION-009 | Gap units (percentage vs 0–3 level) are explicit. | Must | SYSTEM | UI/report labels the unit; no mixed-scale subtraction. |

### 2.17 HOD Review and Approval

*Source: spec §4, §5.13, §25.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-REVIEW-001 | HODs see a review queue of submitted reports/action plans for their department. | Must | HOD | Queue is scoped to authorized departments; items show course, faculty, type, status, submission time. |
| FR-REVIEW-002 | HODs approve a submitted item. | Must | HOD | Approval records reviewer, time, comment; item becomes approved/read-only. |
| FR-REVIEW-003 | HODs return an item for revision with comments. | Must | HOD | Item returns to faculty with comments; resubmission is possible; history retained. |
| FR-REVIEW-004 | Review comments are required when returning an item. | Must | HOD | Empty comment blocks return; comment is visible to faculty. |
| FR-REVIEW-005 | HODs monitor department completion (marks, mappings, surveys, calculations, plans). | Must | HOD | Completion indicators match underlying data; drill-down available. |
| FR-REVIEW-006 | All review actions are audited. | Must | HOD | Actor, action, timestamp, comment, before/after status recorded. |
| FR-REVIEW-007 | Approved items are locked against silent edits. | Should | SYSTEM | Editing an approved item requires a new revision with audit. |

### 2.18 Notifications

*Source: spec §7, §24 (alerts/completion).*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-NOTIF-001 | Users receive in-app notifications for relevant events. | Should | All | Unread count updates; notification links to the target page; mark-as-read works. |
| FR-NOTIF-002 | Optional email notifications can be enabled per event type. | Could | All | Email is sent only when configured; unsubscribe/preferences respected. |
| FR-NOTIF-003 | Faculty/HOD are alerted to missing marks, missing mappings, and incomplete surveys. | Should | FACULTY, HOD | Alert lists the affected course/assessment; resolved items disappear. |
| FR-NOTIF-004 | Review status changes notify the submitting faculty. | Should | FACULTY, HOD | Approve/return triggers a notification with the comment. |

### 2.19 Audit Logs

*Source: spec §21, §23.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-AUDIT-001 | Every material mutation is audited: marks, mappings, configuration, imports, approvals, locks/unlocks, exports, report generation, user/role changes. | Must | SYSTEM | Operation produces an audit record with actor, action, entity, timestamp. |
| FR-AUDIT-002 | Audit logs are searchable by actor, action, entity, date range, and course. | Must | ADMIN, HOD | Filters return correct results; HOD sees only department scope. |
| FR-AUDIT-003 | Audit records include before/after values and an optional reason. | Must | SYSTEM | Mark/config edits show old and new value; reason shown where required. |
| FR-AUDIT-004 | Authentication and access-denied events are logged. | Must | ADMIN | Failed logins and forbidden access attempts appear with correlation ID. |
| FR-AUDIT-005 | Audit retention is configurable and audit records are immutable. | Should | ADMIN | Records cannot be edited/deleted through the application; retention policy enforced. |

### 2.20 System Administration

*Source: spec §5.14, §18, §26.*

| ID | Requirement and expected behaviour | Priority | Role | Acceptance criteria |
|---|---|---|---|---|
| FR-ADMIN-001 | Administrators maintain global settings (institution defaults, timezone, feature flags). | Must | ADMIN | Changes validate and are audited; unsafe values blocked. |
| FR-ADMIN-002 | Authorized users maintain thresholds, target percentages, formative/summative weights, direct/indirect weights, and CO/PO/PSO counts. | Must | ADMIN | Weights must total 100 where applicable; thresholds ordered; changes create a version with effective date. |
| FR-ADMIN-003 | Administrators maintain assessment templates. | Should | ADMIN | Template CRUD with validation; in-use templates are versioned, not mutated. |
| FR-ADMIN-004 | Administrators maintain survey templates and rating labels. | Should | ADMIN | Versioned; in-use surveys keep their original template version. |
| FR-ADMIN-005 | Administrators maintain report templates. | Should | ADMIN | Template version recorded on generated reports. |
| FR-ADMIN-006 | Administrators monitor background jobs (imports, calculations, exports) and failures. | Should | ADMIN | Job list shows status, duration, error summary, retry where safe. |
| FR-ADMIN-007 | Backup and restore controls/runbooks exist and are tested. | Should | ADMIN | Backup status visible; restore drill documented and performed. |
| FR-ADMIN-008 | Operational health endpoints and monitoring are available. | Should | ADMIN | Health check reflects database/storage/job health; alerts configured. |
| FR-ADMIN-009 | Configuration changes are previewed for impact before activation. | Should | ADMIN | Preview shows affected courses/results; activation requires confirmation. |

---

## 3. Non-Functional Requirements

*Source: spec §21, §22.*

### 3.1 Security

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---|---|
| NFR-SEC-001 | TLS for all traffic; encryption at rest for database and object storage. | Must | Production endpoints reject plain HTTP; storage encryption verified. |
| NFR-SEC-002 | RBAC plus course/department/self scopes enforced server-side. | Must | Authorization tests cover every role and scope violation. |
| NFR-SEC-003 | Passwords stored with an adaptive hash; secrets kept out of source control. | Must | No plaintext/reversible password storage; secret scanning passes. |
| NFR-SEC-004 | Uploads are type/size limited, validated, and scanned; stored outside the web root. | Must | Malicious/oversized files rejected; download requires authorization. |
| NFR-SEC-005 | Student PII is minimized, masked in logs, and never exposed publicly. | Must | Log review finds no full student records; unauthenticated access denied. |
| NFR-SEC-006 | Audit trail covers all material changes. | Must | Sample operations produce complete audit records. |
| NFR-SEC-007 | Rate limiting protects authentication and expensive endpoints. | Should | Excess requests receive `429`; limits configurable. |
| NFR-SEC-008 | Dependency and container vulnerability scanning runs in CI. | Should | Build fails or warns per agreed severity threshold. |

### 3.2 Performance

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---|---|
| NFR-PERF-001 | Marks grid loads and saves responsively for a typical course roster. | Must | Benchmark roster size agreed with stakeholders; p95 target documented and met. |
| NFR-PERF-002 | Large imports, calculations, and exports run asynchronously. | Must | Request returns a job ID; UI polls/subscribes; no request timeout. |
| NFR-PERF-003 | List endpoints are paginated and indexed. | Must | No unbounded list query; p95 target met on representative data. |
| NFR-PERF-004 | Report generation does not block interactive requests. | Must | Export queued; UI remains responsive. |
| NFR-PERF-005 | Calculation run time is bounded and monitored. | Should | Run duration recorded; slow runs identifiable. |

> Numeric performance targets are `[PENDING]` stakeholder agreement. Do not invent SLAs.

### 3.3 Scalability and Reliability

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---|---|
| NFR-SCALE-001 | Support multiple departments, courses, and academic terms. | Must | Data model and queries filter by institution/department/term. |
| NFR-SCALE-002 | Background workers scale independently of the API. | Should | Worker count configurable; jobs survive API restart. |
| NFR-REL-001 | Calculation service is deterministic and reproducible. | Must | Same inputs + policy version → identical output. |
| NFR-REL-002 | Imports are transactional and idempotent. | Must | Retry with same idempotency key does not duplicate data. |
| NFR-REL-003 | Reports show the last successful calculation state. | Must | Failed recalculation does not corrupt the last approved snapshot. |
| NFR-REL-004 | Failures are recoverable without data loss. | Should | Backup/restore drill restores a consistent state. |

### 3.4 Maintainability

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---|---|
| NFR-MAINT-001 | Modular services with clear boundaries. | Must | Calculation module independent of web/Excel/reporting. |
| NFR-MAINT-002 | Automated unit/integration tests and an OpenAPI contract. | Must | CI runs tests; contract exists and is validated. |
| NFR-MAINT-003 | Versioned migrations and environment-based configuration. | Must | Fresh database builds from migrations; no manual DDL. |
| NFR-MAINT-004 | Structured logs with correlation IDs. | Must | Requests traceable across layers without PII. |

### 3.5 Accessibility and Responsiveness

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---|---|
| NFR-A11Y-001 | Meet WCAG 2.1 AA for implemented screens. | Must | Automated + manual checks pass for contrast, labels, focus, keyboard. |
| NFR-A11Y-002 | Marks grid is keyboard-operable where feasible. | Must | Full-row entry possible without a mouse; focus visible. |
| NFR-A11Y-003 | Status is conveyed by text/icon, not colour alone. | Must | Grayscale review remains understandable. |
| NFR-RESP-001 | Responsive layouts for desktop, laptop, tablet; marks entry optimized for desktop/tablet. | Must | Layouts usable at agreed breakpoints; no horizontal page scroll except the grid. |
| NFR-RESP-002 | Mobile support for read-only dashboards/surveys where specified. | Could | Core views usable on small screens; not a full data-entry target. |

### 3.6 Compatibility, Data Integrity, Backup

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---|---|
| NFR-COMPAT-001 | Support current major browsers. | Must | Smoke tests pass on agreed browser versions. |
| NFR-COMPAT-002 | Export valid `.xlsx`, PDF, and optional CSV. | Must | Files open in standard tools without repair. |
| NFR-DATA-001 | Enforce relational integrity through keys and constraints. | Must | Orphan records prevented; constraint tests pass. |
| NFR-DATA-002 | Enforce unique student+assessment+question marks and student+course enrolment. | Must | Duplicate insert rejected by database constraint. |
| NFR-DATA-003 | Store exact numeric values; no floating-point drift. | Must | `numeric`/`BigDecimal` used end-to-end. |
| NFR-BACKUP-001 | Scheduled database and file backups. | Must | Backups exist, are encrypted, and retention is configured. |
| NFR-BACKUP-002 | Restore procedure tested periodically. | Should | Documented restore drill succeeds within agreed RTO. |
| NFR-BACKUP-003 | Finalized reports are archived. | Should | Snapshot retrievable after retention period. |

---

## 4. Explicitly Out of Scope (First Release)

From spec §2: LMS integrations, online exam delivery/proctoring, payments, timetable generation, predictive ranking, automated free-text grading, student mobile app.

Additional exclusions for planning clarity:

- Full multi-tenant SaaS billing/administration.
- Public API for third parties.
- Real-time collaborative editing of the marks grid (conflict detection is in scope; co-editing is not).
- AI auto-approval of plans or grades.
- Migration of broken workbook formulas as-is (only validated data is migrated).

---

## 5. Requirement Priorities Summary

| Priority | Meaning | Release expectation |
|---|---|---|
| Must | Core academic correctness, security, or data integrity | Blocks release |
| Should | Important completeness/usability | Target first release; may slip with approval |
| Could | Enhancement | Only if scheduled; no release dependency |

---

## 6. Cross-Cutting Rules

1. **USN/UUID identity** — never row position or name.
2. **Server-side authorization** — every request.
3. **Deterministic calculation** — versioned, traced, `ROUNDUP`.
4. **Transactional imports** — all-or-nothing.
5. **Audit everything material.**
6. **No silent overwrites** — confirm destructive/publish/lock/config actions.
7. **Metadata on outputs** — course, term, timestamp, calculation/policy version.
8. **Pending decisions block implementation** — do not guess.

---

## 7. Assumptions and Constraints

| # | Assumption/constraint | Status |
|---|---|---|
| A-01 | The official specification PDF is the primary requirements source. | Confirmed |
| A-02 | The workbook formulas must be preserved exactly, but the workbook itself must be reconciled before use as a benchmark. | Confirmed (spec §3, §30) |
| A-03 | PostgreSQL stores exact numeric results; Excel is not the system of record. | Confirmed (spec §7, §20) |
| A-04 | An institution may run multiple departments and courses. | Confirmed (spec §22) |
| A-05 | Student login is optional in the first release. | Confirmed (spec §4) |
| A-06 | The stack is recommended, not yet formally approved by ADR. | Constraint |
| A-07 | No hosting provider is selected. | Constraint |
| A-08 | No visual identity is approved. | Constraint |
| A-09 | The official workbook is absent from the repository. | Constraint |

---

## 8. Open Questions (Blocking Decisions)

| ID | Question | Impact | Owner | Status |
|---|---|---|---|---|
| OQ-01 | Which USN cohort is official? (CIE-I 186, CIE-II 221, CIE-III 200; CIE-III does not match.) | Roster, marks, all attainment | Academic owner | Open |
| OQ-02 | What should happen to the 106 `#REF!` cells in `IA` rows 202 and 205–209? | Data validity, parity | Academic owner | Open |
| OQ-03 | Does the course use CO1–CO5 or CO1–CO6? How is CO6 labelled/mapped? | CO configuration, attainment | Academic owner | Open |
| OQ-04 | Is CES Q6 intentionally excluding rating categories 0 and 1? Is it a favourable-rating measure? | Indirect attainment | Academic owner | Open |
| OQ-05 | Is the CIE-I `S` column SEE score the summative source, with max 50 and target 60%? | Summative/direct/final CO | Academic owner | Open |
| OQ-06 | How do CES questions map to COs for indirect attainment? | Indirect CO, PO/PSO | Academic owner | Open |
| OQ-07 | Are PO/PSO grades separate or combined? How is "average mapping weight" defined? | PO/PSO grades | Academic owner | Open |
| OQ-08 | How are not-entered, absent, withheld, exempt, and zero marks treated in denominators? | Every percentage | Academic owner | Open |
| OQ-09 | Who may change weights/thresholds, and what approval/effective-date process applies? | Configuration governance | Institution | Open |
| OQ-10 | Is "Branch" a real organizational level distinct from department? | Institution model, pages | Institution | Open |
| OQ-11 | Is Student access in the first release? | Scope, pages, APIs | Product owner | Open |
| OQ-12 | What are the exact per-question maxima and column-to-total relationships for CIE-II/III? | Assessment templates, parity | Academic owner | Open |
| OQ-13 | Is summative attainment one course-level level applied to all COs, or CO-specific? | Direct CO | Academic owner | Open |
| OQ-14 | What is the report approval/locking policy (which reports need HOD sign-off)? | Workflow, statuses | Institution | Open |
| OQ-15 | How is survey anonymity reconciled with duplicate-response control? | Survey design | Institution | Open |
| OQ-16 | Is USN unique institution-wide or per programme/department? | Student model | Institution | Open |
| OQ-17 | Is SSO mandatory, or is local password + optional MFA acceptable? | Auth design | IT | Open |
| OQ-18 | What is the deployment target (cloud/on-prem) and data-residency requirement? | Deployment | IT | Open |
| OQ-19 | Do assignments A1–A5 contribute to CO attainment, CIE totals, or both? | Calculation, assessment model | Academic owner | Open |
| OQ-20 | Do direct/indirect weights (90/10) also apply to PO/PSO, or only to CO? | PO/PSO | Academic owner | Open |
| OQ-21 | Can faculty co-teach a course with equal write access, or is one primary owner required? | Faculty assignment, permissions | Academic owner | Open |
| OQ-22 | Should HODs see individual student marks, or only aggregates and reports? | Privacy, page access | Institution | Open |
| OQ-23 | Should the marks grid autosave, or require explicit save only? | Grid UX, concurrency | Academic owner | Open |
| OQ-24 | Does the institution require per-session attendance, or are aggregate counts sufficient? | Attendance model | Academic owner | Open |
| OQ-25 | What minimum survey response rate is required before indirect attainment is valid? | Survey validity, reporting | Academic owner | Open |
| OQ-26 | Are blank/invalid COs excluded from the average row, or counted as zero? | CO averages, reports | Academic owner | Open |
| OQ-27 | Does attendance contribute to attainment, or is it reporting-only context? | CIE totals, attainment | Academic owner | Open |

> All open questions also appear in [11 — Calculation Logic](11-CALCULATION-LOGIC.md) with formula-level detail, and are tracked in [16 — Traceability Matrix](16-TRACEABILITY-MATRIX.md).

---

## 9. Requirement Acceptance Summary

A release is requirement-complete when:

- [ ] All **Must** functional requirements have passing acceptance tests.
- [ ] All **Must** non-functional requirements are verified (security, performance benchmarks, accessibility, backup restore).
- [ ] No blocking open question (OQ) remains unresolved for a shipped feature.
- [ ] Calculation parity is signed off against an approved reference dataset.
- [ ] Role-permission and scope tests pass for every role.
- [ ] Import/export round-trips preserve data and metadata.
- [ ] Audit trail is complete for sampled operations.
- [ ] Documentation and traceability matrix are updated.

---

## 10. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial requirements baseline derived from the official specification and project brief. |
| 1.1 | 2026-12-06 | Documentation audit: corrected internal open-questions citation. |
