# 03 — User Roles and Permissions

> **Document ID:** DOC-03
> **Status:** Baseline v1.0 — 2026-12-06
> **Sources:** Official specification §4, §5, §21, §24; project brief.
> **Related:** [02 Requirements](02-REQUIREMENTS.md) · [04 Pages](04-PAGE-STRUCTURE.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [12 Testing](12-TESTING-STRATEGY.md)

---

## 1. Access-Control Model

The platform uses **Role-Based Access Control (RBAC) combined with data scopes** (spec §4).

```mermaid
flowchart LR
    U["User"] --> UR["Role assignment<br/>+ scope"]
    UR --> R["Role<br/>permissions"]
    UR --> S["Scope<br/>institution / department / course / self"]
    R --> D{"Authorization<br/>decision"}
    S --> D
    D -->|allow| A["Resource action"]
    D -->|deny| X["403 Forbidden"]
```

**Principles**

1. **Deny by default.** A permission must be granted explicitly.
2. **Server-side enforcement.** The UI may hide controls, but the API is the authority.
3. **Least privilege.** Users receive the minimum role and scope needed.
4. **Scope narrows permission.** A faculty member with `marks:write` may write marks only for assigned courses.
5. **Separation of duties.** Administrative configuration is separate from course-level settings; HOD approval is separate from faculty submission.
6. **Auditability.** Role/scope changes and access denials are logged.

**Confirmed role list (spec §4):**

| Role code | Display name | First-release status |
|---|---|---|
| `SYSTEM_ADMIN` | System Administrator | Confirmed |
| `HOD_REVIEWER` | HOD / Department Reviewer | Confirmed |
| `COURSE_FACULTY` | Course Faculty | Confirmed |
| `STUDENT` | Student | Optional (spec: "optional in phase 1") |

> A user may hold more than one role (for example, a faculty member who is also an HOD). Permissions are the union of role grants, still bounded by each grant's scope.

---

## 2. Role Definitions

### 2.1 System Administrator (`SYSTEM_ADMIN`)

**Purpose:** Operate the platform and its academic configuration.

**Responsibilities**

- Manage institution profile, departments, academic years, semesters, sections.
- Create users, assign roles, assign scopes, deactivate users.
- Maintain global settings, assessment/survey/report templates.
- Maintain thresholds, weights, CO/PO/PSO counts, and calculation policy versions.
- Monitor imports, calculations, exports, and job failures.
- Manage backup/restore operations and audit review.
- Approve configuration changes where policy requires.

**Scope:** Institution-wide.

**Explicit restrictions**

- Cannot silently change approved calculation policy; changes are versioned and audited.
- Cannot edit a locked/approved academic record without an audited unlock.
- Cannot view or set plaintext passwords.
- Cannot remove the last active administrator.

### 2.2 Course Faculty (`COURSE_FACULTY`)

**Purpose:** Own the academic delivery and assessment of assigned courses.

**Responsibilities**

- View assigned courses only.
- Maintain course outcomes, course settings within policy.
- Build assessments, questions, choice groups, and CO mappings.
- Enter/import marks and attendance.
- Import rosters (within assigned course scope) and manage enrolment.
- Run calculations, view CO/PO/PSO attainment for assigned courses.
- Build and publish surveys; view analytics.
- Generate student/course reports.
- Draft action plans and submit for review.
- Respond to HOD revision requests.

**Scope:** Only courses where the user has an active `course_faculty` assignment; department read access is **not** implied.

**Explicit restrictions**

- Cannot access unassigned courses or their students.
- Cannot change institution-wide thresholds or policy.
- Cannot approve their own submissions.
- Cannot edit locked marks without an authorized unlock.
- Cannot change a student's USN or historical identity.
- Cannot delete audit records.

### 2.3 HOD / Department Reviewer (`HOD_REVIEWER`)

**Purpose:** Monitor and approve academic delivery within authorized departments.

**Responsibilities**

- View department dashboards, courses, faculty completion, and attainment.
- Review submitted CO/PO/PSO reports and action plans.
- Approve or return items with comments.
- Monitor missing marks, mappings, surveys, and pending reviews.
- View department-scoped audit records.
- Export department reports.

**Scope:** Authorized department(s) only. If the user is also faculty, course actions remain limited to assigned courses.

**Explicit restrictions**

- Cannot access another department's data.
- Cannot edit faculty marks directly (review and return, not overwrite).
- Cannot approve an item they authored.
- Cannot change global configuration unless separately granted `SYSTEM_ADMIN`.

### 2.4 Student (`STUDENT`) — Optional

**Purpose:** View own published results and submit surveys.

**Responsibilities**

- View own published marks and reports.
- Submit a course-end survey within the window.
- View permitted feedback (per institution policy).

**Scope:** Self only; only published/approved records.

**Explicit restrictions**

- Cannot view other students' data, drafts, or internal notes.
- Cannot see unpublished marks.
- Cannot edit marks or reports.
- Cannot view audit logs.
- Anonymous survey responses must not be linkable back to the student.

---

## 3. Scope Model

| Scope type | Applies to | Meaning | Example |
|---|---|---|---|
| `INSTITUTION` | Admin | All data in the institution | Admin manages all departments |
| `DEPARTMENT` | HOD, Admin | Data for one or more departments | HOD reviews CSE department courses |
| `COURSE` | Faculty | Data for specific course offerings | Faculty edits marks for `1BCS302-A` |
| `SELF` | Student | Own records only | Student views own report |

**Scope resolution order:** institution → department → course → self. A permission check requires both the action permission and a matching scope.

**Examples**

| Request | Result |
|---|---|
| Faculty A requests marks for Course X (assigned) | Allow |
| Faculty A requests marks for Course Y (not assigned) | `403` |
| HOD (CSE) requests PO report for ECE course | `403` |
| HOD (CSE) requests CSE department completion | Allow |
| Student requests own report | Allow |
| Student requests another student's report | `403` |
| Admin requests any course | Allow (audited) |

---

## 4. Permission Matrix

**Legend:** `C` create · `R` read · `U` update · `D` delete/deactivate · `A` approve/return · `X` execute (calculate/import/export) · `—` no access · `S` scoped (see notes).

| Resource / capability | System Admin | Course Faculty | HOD Reviewer | Student |
|---|---|---|---|---|
| Institution profile | CRUD | R | R | — |
| Departments | CRUD | R (own) | R (own dept) | — |
| Branches `[PENDING OQ-10]` | CRUD | R (own) | R (own dept) | — |
| Academic years | CRUD | R | R | — |
| Semesters | CRUD | R | R | — |
| Sections | CRUD | R (own) | R (own dept) | — |
| Users | CRUD | R (self) | R (self) | R (self) |
| Roles & role assignments | CRUD | — | — | — |
| User scopes | CRUD | — | — | — |
| Courses | CRUD | R/U (assigned) | R (dept) | R (enrolled, published) |
| Faculty assignment | CRUD | R (assigned) | R (dept) | — |
| Course outcomes | CRUD | CRUD (assigned) | R (dept) | R (published) |
| PO definitions | CRUD | R | R | — |
| PSO definitions | CRUD | R | R | — |
| CO→PO/PSO mapping | R/U | R/U (assigned) | R (dept) | — |
| Students | CRUD | R/C/U (assigned course roster) | R (dept) | R (self) |
| Student enrolment | CRUD | CRUD (assigned) | R (dept) | R (self) |
| Roster import | X | X (assigned) | R | — |
| Assessments | CRUD | CRUD (assigned) | R (dept) | — |
| Questions / choice groups | CRUD | CRUD (assigned) | R (dept) | — |
| Assessment templates | CRUD | R | R | — |
| CO mapping (questions) | R/U | R/U (assigned) | R (dept) | — |
| Marks | R (all, audited) | CRUD (assigned, unlocked) | R (dept) | R (own, published) |
| Attendance | R | CRUD (assigned) | R (dept) | R (own, published) |
| Marks import | X | X (assigned) | R | — |
| Calculations | X (any) | X (assigned) | R | — |
| CO attainment | R | R (assigned) | R (dept) | R (own, published) |
| PO/PSO attainment | R | R (assigned) | R (dept) | — |
| Surveys (build/publish) | R/U (templates) | CRUD (assigned) | R (dept) | — |
| Survey responses | R (aggregate) | R (aggregate) | R (aggregate) | C (own) |
| Survey analytics | R | R (assigned) | R (dept) | — |
| Student reports | R | R/X (assigned) | R/X (dept) | R (own, published) |
| Course reports | R | R/X (assigned) | R/X (dept) | — |
| Action plans | R | CRUD (assigned, draft/submitted) | R/A (dept) | — |
| Review queue | R | R (own submissions) | R/A (dept) | — |
| Configuration / policy | CRUD | R | R | — |
| Assessment templates (admin) | CRUD | R | R | — |
| Survey templates (admin) | CRUD | R | R | — |
| Report templates | CRUD | R | R | — |
| Notifications | R/U (own) | R/U (own) | R/U (own) | R/U (own) |
| Audit logs | R (institution) | R (own actions) | R (dept) | — |
| Import/export jobs | R/X (all) | R/X (assigned) | R (dept) | — |
| System health / backups | R/X | — | — | — |

**Notes**

- "Admin R (all, audited)" for marks is a support capability, not a routine edit path. Any admin mark edit requires reason and audit.
- Faculty `R/U` on course outcomes is limited to the assigned offering and to pre-approval states.
- HOD `R (dept)` is read-only except approval actions.
- Student access is not enabled until OQ-11 is approved.

---

## 5. Page Access Matrix

Page IDs and routes are defined in [04 — Page Structure](04-PAGE-STRUCTURE.md).

| Page group | Pages | Admin | Faculty | HOD | Student |
|---|---|---|---|---|---|
| Authentication | PG-01…PG-03 | ✔ | ✔ | ✔ | ✔ |
| Admin console | PG-10…PG-26 | ✔ | — | — | — |
| Faculty dashboard | PG-30…PG-32 | R | ✔ | R (dept) | — |
| Course workspace | PG-32…PG-34 | R | ✔ (assigned) | R (dept) | — |
| Assessments | PG-35…PG-38 | R | ✔ (assigned) | R (dept) | — |
| Marks entry | PG-39 | R | ✔ (assigned) | R (dept) | — |
| Attendance | PG-40 | R | ✔ (assigned) | R (dept) | — |
| Import center | PG-41 | ✔ | ✔ (assigned) | R | — |
| Survey | PG-42…PG-43 | R | ✔ (assigned) | R (dept) | — |
| CO attainment | PG-44 | R | ✔ (assigned) | ✔ (dept) | — |
| PO/PSO | PG-45…PG-46 | R | ✔ (assigned) | ✔ (dept) | — |
| Reports | PG-47…PG-49, PG-52 | R | ✔ (assigned) | ✔ (dept) | R (own) |
| Action plans | PG-50…PG-51 | R | ✔ (assigned) | ✔ (dept, review) | — |
| HOD console | PG-60…PG-65 | R | — | ✔ | — |
| Student portal | PG-70…PG-74 | — | — | — | ✔ (optional) |
| Common | PG-80…PG-82 | ✔ | ✔ | ✔ | ✔ |

---

## 6. Detailed Restrictions

### 6.1 Faculty Restrictions

1. Access is limited to courses with an active assignment. Assignment removal takes effect immediately.
2. Faculty cannot self-assign to a course.
3. Faculty cannot alter the official roster's USN or student identity.
4. Faculty cannot edit marks after lock/submission without an authorized unlock.
5. Faculty cannot change institution-wide thresholds, weights, or templates.
6. Faculty cannot approve their own action plans or reports.
7. Faculty cannot access another faculty member's draft marks or plans unless co-assigned to the same course.
8. Faculty cannot export student data outside the approved export formats.

### 6.2 HOD Restrictions

1. Department scope is explicit; cross-department access is denied even with a direct URL.
2. HODs review and comment; they do not overwrite faculty marks.
3. HODs cannot approve items they authored (separation of duties).
4. HODs cannot grant roles or change scopes.
5. HODs see aggregated survey data, not individual anonymous responses.

### 6.3 Student Restrictions

1. Self-scope only; all queries are filtered by the authenticated student identity.
2. Only published/approved marks and reports are visible.
3. Survey submission is once per survey per policy; anonymous mode stores no identity link.
4. No access to audit logs, configuration, other students, or internal review comments.
5. Students cannot download institution-wide reports.

### 6.4 Administrator Restrictions

1. Admin actions on academic records require reason and are audited.
2. Admin cannot bypass calculation policy versions; a recalculation uses a defined policy.
3. Admin cannot delete audit entries.
4. Admin cannot view passwords.
5. Admin cannot remove the last active admin.

---

## 7. Proposed Permission Codes

`[PROPOSED]` — implementation detail; confirm naming before coding.

```text
Format: <resource>:<action>[:<scope>]

Examples:
  institution:read
  department:manage:institution
  user:manage:institution
  course:read:course
  course:update:course
  assessment:manage:course
  marks:read:course
  marks:write:course
  marks:unlock:institution
  calculation:run:course
  attainment:read:course
  survey:respond:self
  actionplan:submit:course
  review:approve:department
  config:manage:institution
  audit:read:institution
```

**Mapping**

| Role | Granted permissions (indicative) |
|---|---|
| `SYSTEM_ADMIN` | `*:manage:institution`, `audit:read:institution`, `job:manage:institution` |
| `COURSE_FACULTY` | `course:*:course`, `assessment:*:course`, `marks:*:course`, `calculation:run:course`, `actionplan:*:course`, `report:export:course` |
| `HOD_REVIEWER` | `course:read:department`, `attainment:read:department`, `report:read:department`, `review:approve:department`, `audit:read:department` |
| `STUDENT` | `marks:read:self`, `report:read:self`, `survey:respond:self` |

> Wildcards are illustrative only. Implement explicit permission constants; do not ship a string-wildcard evaluator without tests.

> **Implementation status (Member 1, 2026-12-07):** the explicit constants live in
> `auth.permission.Permission`, the role matrix in `auth.permission.RolePermissionCatalog`, and the
> scope decision in `auth.permission.AuthorizationService`. Code names are treated as stable until
> the API contract confirms them; see [ADR-005](decisions/ADR-005-rbac-and-scope-enforcement.md).

---

## 8. Edge Cases and Rules

| Scenario | Required behaviour |
|---|---|
| Faculty removed from a course | Access revoked immediately; in-progress unsaved edits rejected on next request; audit records retained. |
| Faculty reassigned mid-term | New faculty gains access; old faculty loses write access; submitted/locked data unchanged. |
| HOD changes department | New department scope applies; old department access revoked; audit recorded. |
| User holds Faculty + HOD | Union of permissions; approval of own authored item still blocked. |
| Admin edits locked marks | Requires `marks:unlock`, reason, and audit; creates a new calculation run. |
| Student tries another student's report URL | `403`, not `404` leakage; access-denied event logged. |
| Anonymous survey | No `student_id` stored; duplicate control uses a one-way token per survey. |
| Account deactivated | Existing sessions invalidated or rejected on next request; records retained. |
| Role removed | Access revoked on next authorization check; no cached permanent grant. |
| Cross-institution request | Denied; all queries include institution scope. |
| Last admin deactivation | Blocked with a business-rule error. |
| Approved action plan edit | Requires reopening/revision; previous approval retained in history. |

---

## 9. Authorization Testing Requirements

Every role × scope combination must be tested, including negative cases (IDOR). See [12 — Testing Strategy](12-TESTING-STRATEGY.md) §7.

Minimum matrix:

| Test | Expected |
|---|---|
| Faculty reads assigned course | 200 |
| Faculty reads unassigned course | 403 |
| Faculty writes marks in locked assessment | 409/403 |
| HOD reads own department | 200 |
| HOD reads other department | 403 |
| HOD approves own authored plan | 403 |
| Student reads own published report | 200 |
| Student reads another student's report | 403 |
| Student reads unpublished marks | 403/404 |
| Unauthenticated request to protected endpoint | 401 |
| Admin edits marks without reason | 400 |
| Deactivated user requests any endpoint | 401 |

---

## 10. Open Questions

| ID | Question | Impact |
|---|---|---|
| OQ-09 | Who may change weights/thresholds, and what approval applies? | Admin vs HOD vs academic committee. |
| OQ-10 | Is Branch a real level above/below Department? | Role scoping and pages. |
| OQ-11 | Is Student access in the first release? | Scope, pages, APIs, tests. |
| OQ-14 | Which reports require HOD approval and locking? | Review workflow. |
| OQ-17 | Is SSO mandatory or optional? | Authentication UX and role provisioning. |
| OQ-21 | Can faculty co-teach a course with equal write access? | `course_faculty` role-in-course model. |
| OQ-22 | Should HODs see individual student marks or only aggregates? | Privacy and page access. |

Add new questions to [02 §8](02-REQUIREMENTS.md#8-open-questions-blocking-decisions) and [11 §20](11-CALCULATION-LOGIC.md#20-open-calculation-questions).

---

## 11. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial role and permission model derived from spec §4 and §21. |
