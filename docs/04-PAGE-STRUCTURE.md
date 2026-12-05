# 04 — Page Structure

> **Document ID:** DOC-04
> **Status:** Baseline v1.0 — 2026-12-06
> **Sources:** Official specification §5, §6, §24; role model in `03`.
> **Related:** [03 Roles](03-USER-ROLES-AND-PERMISSIONS.md) · [05 Workflow](05-USER-WORKFLOW.md) · [06 UI/UX](06-UI-UX-GUIDELINES.md) · [07 Frontend](07-FRONTEND-ARCHITECTURE.md)

---

## 1. Page Conventions

### 1.1 Application Shell

| Element | Behaviour |
|---|---|
| **Sidebar** | Persistent on desktop; collapsible; role-filtered. Spec §6 groups: Dashboard, Courses, Students, Assessments, Marks Entry, CO Mapping, Survey, CO Attainment, PO/PSO, Student Reports, Action Plans, Import/Export, Settings. |
| **Header** | Institution/course context, active academic term, global search (where role permits), notifications bell, profile menu, sign out. |
| **Breadcrumbs** | Course code/title context on all course-scoped pages. |
| **Content** | Max-width fluid; tables and grids may use full width. |
| **Footer** | App version, documentation link, calculation policy version where relevant. |
| **Guard** | Every route declares authentication + role + scope. Unauthorized → `/403`; unauthenticated → `/login?returnTo=…`. |

### 1.2 Page Type Rules

| Type | Use when | Examples |
|---|---|---|
| **Independent route** | Deep-linkable, bookmarkable, has its own data load, or needs browser back/forward | Course workspace, marks entry, attainment dashboard, review detail |
| **Tab (routed)** | Belongs to a parent entity and should be shareable | Course workspace tabs; assessment editor steps |
| **Modal/drawer** | Short create/edit of a small entity without leaving context | Create department, add faculty, edit CO, confirm lock |
| **Workflow step** | Ordered, validated multi-step process | Assessment builder (details → questions → groups → mapping → publish) |
| **Inline panel** | Read-only detail or secondary content | Drill-down evidence panel, audit detail |

### 1.3 Standard States

Every page defines:

- **Empty** — explanation + primary call to action (or a permission-aware message).
- **Loading** — skeleton or progress indicator; no layout shift.
- **Error** — human-readable message + retry; correlation ID for support.
- **Forbidden** — 403 page or inline "not authorized" state; never leak record existence.
- **Success** — toast/inline confirmation; destructive/publish/lock actions require confirmation.

### 1.4 Abbreviations

`ADMIN` = System Administrator · `FACULTY` = Course Faculty · `HOD` = HOD/Department Reviewer · `STUDENT` = Student (optional) · `—` = not applicable.

---

## 2. Authentication Pages

### PG-01 — Login

| Attribute | Specification |
|---|---|
| **Purpose** | Authenticate a user and route to the role-appropriate landing page. |
| **Accessible roles** | Public (unauthenticated). |
| **Route** | `/login` |
| **Sidebar location** | None. Centered auth layout. |
| **Page layout** | Split or centered card: institution branding, product name, login form, help links. |
| **Main sections** | Brand panel; credential form; SSO button (if configured); recovery link; security notice. |
| **UI components** | Card, text inputs, password input with show/hide, primary button, inline alert, SSO button, loading spinner. |
| **Form fields** | Identifier/email (required); password (required); "Remember me" only if policy allows; institution selector only if multi-institution. |
| **Table columns** | — |
| **Buttons/actions** | Sign in; forgot password; SSO sign in (conditional). |
| **Filters/search** | — |
| **Validation** | Required fields; trim identifier; generic auth error; rate-limit message; disabled submit while pending. |
| **Empty state** | Not applicable. |
| **Loading state** | Button spinner; form disabled during request; SSO redirect indicator. |
| **Error state** | Inline alert: invalid credentials, inactive account, locked account, service unavailable; correlation ID in details. |
| **Navigation** | Success → role landing (`/admin`, `/dashboard`, `/hod`, `/student`) or safe `returnTo`; forgot → `/forgot-password`. |
| **Route type** | Independent route (public). |

### PG-02 — Forgot Password

| Attribute | Specification |
|---|---|
| **Purpose** | Request a password-reset link without revealing whether an account exists. |
| **Accessible roles** | Public. |
| **Route** | `/forgot-password` |
| **Sidebar location** | None. |
| **Page layout** | Centered card matching login. |
| **Main sections** | Instructions; identifier form; success message. |
| **UI components** | Card, email/identifier input, submit button, alert. |
| **Form fields** | Email/identifier (required, format validated). |
| **Table columns** | — |
| **Buttons/actions** | Send reset link; back to login. |
| **Filters/search** | — |
| **Validation** | Valid identifier format; same generic success message for known/unknown accounts; rate limit. |
| **Empty state** | Not applicable. |
| **Loading state** | Submit spinner. |
| **Error state** | Generic failure + retry; no account enumeration. |
| **Navigation** | Back → `/login`; success → confirmation state. |
| **Route type** | Independent route (public). |

### PG-03 — Reset Password

| Attribute | Specification |
|---|---|
| **Purpose** | Set a new password using a valid single-use token. |
| **Accessible roles** | Public (token holder). |
| **Route** | `/reset-password?token=…` |
| **Sidebar location** | None. |
| **Page layout** | Centered card. |
| **Main sections** | Token validation notice; new password form; policy hints. |
| **UI components** | Password inputs, strength/policy checklist, submit, alert. |
| **Form fields** | New password; confirm password. |
| **Table columns** | — |
| **Buttons/actions** | Set password; back to login. |
| **Filters/search** | — |
| **Validation** | Token valid/not expired; password meets policy; confirmation matches; single use. |
| **Empty state** | Not applicable. |
| **Loading state** | Submit spinner. |
| **Error state** | Invalid/expired token with link to request a new one. |
| **Navigation** | Success → `/login` with message; invalid → `/forgot-password`. |
| **Route type** | Independent route (public). |

---

## 3. System Administrator Pages

### PG-10 — Admin Dashboard

| Attribute | Specification |
|---|---|
| **Purpose** | Operational overview of institution setup, academic activity, job health, and configuration alerts. |
| **Accessible roles** | ADMIN (HOD may see a read-only department variant via PG-60). |
| **Route** | `/admin` |
| **Sidebar location** | Admin → Dashboard. |
| **Page layout** | Header with active term; KPI cards; charts; alert list; quick actions. |
| **Main sections** | Setup completeness; user/role counts; active courses; job failures; pending imports/exports; recent audit events; policy version status. |
| **UI components** | KPI cards, bar/donut charts, status badges, data table (recent activity), alert banners, quick-action buttons. |
| **Form fields** | — |
| **Table columns** | Recent activity: time, actor, action, entity, result. Job failures: job, type, status, started, error. |
| **Buttons/actions** | Create user; create course; open configuration; view jobs; view audit. |
| **Filters/search** | Academic year (default active); date range for activity. |
| **Validation** | — |
| **Empty state** | Setup checklist with links when institution/calendar/courses are missing. |
| **Loading state** | Card/chart skeletons. |
| **Error state** | Per-widget error with retry; page remains usable. |
| **Navigation** | → PG-11…PG-26; course drill-down → PG-18. |
| **Route type** | Independent route. |

### PG-11 — Institution Profile

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain institution identity and report branding. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/institution` |
| **Sidebar location** | Admin → Institution. |
| **Page layout** | Single-column form with side preview card. |
| **Main sections** | Identity; contact/address; branding; locale/timezone; save bar. |
| **UI components** | Form, logo upload with preview, timezone select, save/cancel, unsaved-changes guard. |
| **Form fields** | Name*, code*, address, contact email, phone, logo, timezone*, locale. |
| **Table columns** | — |
| **Buttons/actions** | Save; upload/replace logo; cancel. |
| **Filters/search** | — |
| **Validation** | Name/code required; code unique; email format; logo type/size; timezone valid. |
| **Empty state** | First-run setup prompt. |
| **Loading state** | Form skeleton. |
| **Error state** | Field errors; upload failure; save conflict. |
| **Navigation** | Save → stay with success toast; breadcrumb → PG-10. |
| **Route type** | Independent route. |

### PG-12 — Departments and Branches

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain academic departments; optional branch level pending OQ-10. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/departments` |
| **Sidebar location** | Admin → Departments. |
| **Page layout** | Tabs: Departments (default), Branches (disabled with "pending approval" note until OQ-10). |
| **Main sections** | Toolbar; department table; create/edit drawer. |
| **UI components** | Tabs, search, table, status badge, drawer form, confirm-delete dialog. |
| **Form fields** | Department: name*, code*, HOD (optional), status. Branch (pending): name*, code*, parent relationship*. |
| **Table columns** | Code, Name, HOD, Active courses, Status, Updated, Actions. |
| **Buttons/actions** | Create department; edit; deactivate; view courses. |
| **Filters/search** | Search by code/name; status filter. |
| **Validation** | Unique code within institution; name required; cannot hard-delete with active courses. |
| **Empty state** | "No departments yet" + Create. |
| **Loading state** | Table skeleton. |
| **Error state** | Load/save error with retry; delete-blocked explanation. |
| **Navigation** | Row → PG-17 filtered by department; create → drawer; branch tab disabled. |
| **Route type** | Independent route; create/edit in drawer. |

### PG-13 — Academic Calendar (Years and Semesters)

| Attribute | Specification |
|---|---|
| **Purpose** | Define academic years and semesters used to scope course offerings. |
| **Accessible roles** | ADMIN; FACULTY/HOD read-only context selector. |
| **Route** | `/admin/academic-calendar` |
| **Sidebar location** | Admin → Academic Calendar. |
| **Page layout** | Master–detail: year list left, semester table right. |
| **Main sections** | Year list; active-year indicator; semester table; create/edit dialogs. |
| **UI components** | List, table, date pickers, active toggle, dialogs. |
| **Form fields** | Year: label*, start date*, end date*, active. Semester: number*, label*, start*, end*. |
| **Table columns** | Semesters: number, label, start, end, status, actions. |
| **Buttons/actions** | Add year; edit; activate; add semester; edit semester. |
| **Filters/search** | Year selector. |
| **Validation** | End > start; semester dates within year; unique semester number per year; one active year. |
| **Empty state** | "Create your first academic year." |
| **Loading state** | Pane skeletons. |
| **Error state** | Inline date errors; overlap warnings. |
| **Navigation** | Activate → refresh dashboards; back → PG-10. |
| **Route type** | Independent route; dialogs for edit. |

### PG-14 — Sections

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain class sections for course offerings. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/sections` |
| **Sidebar location** | Admin → Sections. |
| **Page layout** | Toolbar + table + drawer. |
| **Main sections** | Department filter; section list; create/edit. |
| **UI components** | Table, filter, drawer, status badge. |
| **Form fields** | Department*, name*, code*, status. |
| **Table columns** | Code, Name, Department, Courses, Status, Actions. |
| **Buttons/actions** | Create; edit; deactivate. |
| **Filters/search** | Department; search by code/name. |
| **Validation** | Unique code within department; required fields; block delete if referenced. |
| **Empty state** | "No sections in this department." |
| **Loading state** | Table skeleton. |
| **Error state** | Save error; delete blocked. |
| **Navigation** | → PG-17 filtered by section. |
| **Route type** | Independent route; drawer. |

### PG-15 — Users and Roles

| Attribute | Specification |
|---|---|
| **Purpose** | Manage accounts, roles, and data scopes. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/users` |
| **Sidebar location** | Admin → Users & Roles. |
| **Page layout** | Toolbar; filter bar; paginated table; right drawer for create/edit; role/scope modal. |
| **Main sections** | Search/filter; user table; create/edit drawer; role assignment; scope assignment; deactivation. |
| **UI components** | Table, badges, multi-select, drawer, modal, pagination, confirm dialog. |
| **Form fields** | Name*, email/identifier*, department, employee code, status, roles*, scopes*. |
| **Table columns** | Name, Email/ID, Department, Roles, Scope summary, Status, Last login, Actions. |
| **Buttons/actions** | Create user; edit; assign roles; assign scopes; deactivate/reactivate; reset password. |
| **Filters/search** | Search name/email/ID; role; department; status. |
| **Validation** | Unique email/identifier; at least one role; scope required for faculty/HOD; last-admin guard; cannot deactivate self without another admin. |
| **Empty state** | "No users match" + clear filters/create. |
| **Loading state** | Table skeleton; drawer save spinner. |
| **Error state** | Duplicate error; role/scope conflict; last-admin error. |
| **Navigation** | Row → edit drawer; audit link → PG-24 filtered by actor. |
| **Route type** | Independent route; create/edit in drawer; role/scope in modal. |

### PG-16 — Students (Institution Roster)

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain the institution-wide student roster and import records. |
| **Accessible roles** | ADMIN; FACULTY read/write only for assigned course rosters via PG-34. |
| **Route** | `/admin/students` |
| **Sidebar location** | Admin → Students. |
| **Page layout** | Toolbar + import panel + paginated table + detail drawer. |
| **Main sections** | Search; department/programme filter; roster table; import wizard entry; detail; enrolment summary. |
| **UI components** | Table, search, filters, import button, drawer, status badge. |
| **Form fields** | USN*, name*, department*, programme, email, status. |
| **Table columns** | USN, Name, Department, Programme, Enrolled courses, Status, Updated, Actions. |
| **Buttons/actions** | Add student; import roster; edit; deactivate; view enrolments. |
| **Filters/search** | USN/name search; department; status; programme. |
| **Validation** | USN required/unique/normalized; name required; email format; deactivation rules. |
| **Empty state** | "No students yet" + import/add. |
| **Loading state** | Table + import status skeleton. |
| **Error state** | Duplicate USN; import error summary; retry. |
| **Navigation** | Import → PG-41 (admin variant) or wizard; row → detail; course → PG-18. |
| **Route type** | Independent route; detail drawer; import wizard modal. |

### PG-17 — Courses (Admin)

| Attribute | Specification |
|---|---|
| **Purpose** | Browse and manage all course offerings. |
| **Accessible roles** | ADMIN; FACULTY sees only assigned (may be redirected to PG-31); HOD read-only department view. |
| **Route** | `/admin/courses` |
| **Sidebar location** | Admin → Courses. |
| **Page layout** | Filter bar + table + create dialog. |
| **Main sections** | Filters; course table; create; status/completion indicators. |
| **UI components** | Table, filters, badges, create dialog, pagination. |
| **Form fields** | Code*, title*, department*, academic year*, semester*, section*, credits, status. |
| **Table columns** | Code, Title, Department, Year/Sem, Section, Faculty, Students, COs, Status, Completion. |
| **Buttons/actions** | Create course; open workspace; edit; archive. |
| **Filters/search** | Year, semester, department, section, status; search code/title. |
| **Validation** | Unique code per offering context; required fields; section belongs to department. |
| **Empty state** | "No courses for this term." |
| **Loading state** | Table skeleton. |
| **Error state** | Load/save errors; duplicate offering warning. |
| **Navigation** | Row → PG-18; create → dialog → PG-18. |
| **Route type** | Independent route; create dialog. |

### PG-18 — Course Detail (Admin)

| Attribute | Specification |
|---|---|
| **Purpose** | Administrative view of a course offering, its faculty, roster, and configuration status. |
| **Accessible roles** | ADMIN; HOD read-only (dept). |
| **Route** | `/admin/courses/:courseId` |
| **Sidebar location** | Admin → Courses → Detail. |
| **Page layout** | Header with status; summary cards; tabs (Overview, Faculty, Students, Configuration). |
| **Main sections** | Metadata; faculty assignments; enrolment summary; CO list; assessment completion; audit link. |
| **UI components** | Tabs, description list, cards, table, badges. |
| **Form fields** | Editable metadata in modal/drawer (code locked after marks exist). |
| **Table columns** | Faculty: name, role, assigned. Students: USN, name, status. |
| **Buttons/actions** | Edit metadata; assign faculty; view roster; archive; open as faculty (audited). |
| **Filters/search** | Student search within roster. |
| **Validation** | Cannot change term/section after marks/calculations exist without a migration decision. |
| **Empty state** | "No faculty assigned" / "No students enrolled". |
| **Loading state** | Section skeletons. |
| **Error state** | Not found/forbidden; save conflict. |
| **Navigation** | → PG-19; → PG-24 filtered; → PG-32 (faculty view, if authorized). |
| **Route type** | Independent route with routed tabs. |

### PG-19 — Faculty Assignments

| Attribute | Specification |
|---|---|
| **Purpose** | Assign faculty to a course and designate a primary owner. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/courses/:courseId/faculty` |
| **Sidebar location** | Admin → Courses → Faculty. |
| **Page layout** | Table + add-faculty modal. |
| **Main sections** | Current assignments; add faculty; role-in-course; removal with history. |
| **UI components** | Table, searchable select, modal, confirm dialog, badges. |
| **Form fields** | Faculty user*, role in course (primary/co-faculty). |
| **Table columns** | Name, Email, Role in course, Assigned at, Assigned by, Actions. |
| **Buttons/actions** | Add; change role; remove; view audit. |
| **Filters/search** | Search faculty by name/email. |
| **Validation** | At least one primary before publish; duplicate assignment blocked; removal requires confirmation. |
| **Empty state** | "No faculty assigned." |
| **Loading state** | Table skeleton. |
| **Error state** | Already assigned; last primary removal blocked. |
| **Navigation** | Back → PG-18; audit → PG-24. |
| **Route type** | Tab/route under course detail. |

### PG-20 — Configuration and Calculation Policy

| Attribute | Specification |
|---|---|
| **Purpose** | View and version academic thresholds, weights, targets, and counts used by the calculation engine. |
| **Accessible roles** | ADMIN (edit); FACULTY/HOD read-only. |
| **Route** | `/admin/configuration` |
| **Sidebar location** | Admin → Configuration. |
| **Page layout** | Policy summary header; grouped settings form; version history table; impact preview panel. |
| **Main sections** | Current active policy; thresholds; weights; targets; CO/PO/PSO counts; rounding policy; version history; approval/effective date; impact preview. |
| **UI components** | Form sections, numeric inputs, validation messages, version table, diff viewer, confirm-activation modal. |
| **Form fields** | Target student score (60); thresholds (50/60/70); formative weight (50); summative weight (50); direct weight (90); indirect weight (10); CO count; PO count; PSO count; reporting rounding; effective date. |
| **Table columns** | Version, Status, Effective from, Approved by, Created, Actions. |
| **Buttons/actions** | Create draft version; validate; preview impact; activate; duplicate; view diff. |
| **Filters/search** | Version status. |
| **Validation** | Weights total 100 where applicable; thresholds strictly ordered; 0–100 ranges; effective date not in the past for activation (policy); approval required. |
| **Empty state** | Seed default policy from approved workbook values (after approval). |
| **Loading state** | Form skeleton. |
| **Error state** | Invalid total; unordered thresholds; activation conflict. |
| **Navigation** | Impact preview → affected courses list; activation → recalculation queue → PG-25. |
| **Route type** | Independent route; version diff in drawer/modal. |

### PG-21 — Assessment Templates

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain reusable assessment structures (e.g., CIE-I/II/III) without course data. |
| **Accessible roles** | ADMIN (manage); FACULTY read-only. |
| **Route** | `/admin/assessment-templates` |
| **Sidebar location** | Admin → Assessment Templates. |
| **Page layout** | List + template editor. |
| **Main sections** | Template list; structure editor (questions, max marks, choice groups); versioning. |
| **UI components** | Table, editor, drag/reorder, numeric inputs, choice-group builder, preview. |
| **Form fields** | Template name*, type*, total max marks, question labels, sub-questions, max marks, choice groups/rules. |
| **Table columns** | Name, Type, Questions, Total max, Version, Status, Updated. |
| **Buttons/actions** | Create; duplicate; edit; version; archive; preview. |
| **Filters/search** | Type, status, search. |
| **Validation** | Unique name+version; maxima > 0; group rules valid; total consistent. |
| **Empty state** | "No templates yet." |
| **Loading state** | List/editor skeleton. |
| **Error state** | Invalid structure; in-use version cannot be mutated. |
| **Navigation** | Use in assessment → PG-36. |
| **Route type** | Independent route; editor may be a full page. |

### PG-22 — Survey Templates

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain reusable CES templates and rating-scale labels. |
| **Accessible roles** | ADMIN (manage); FACULTY read-only. |
| **Route** | `/admin/survey-templates` |
| **Sidebar location** | Admin → Survey Templates. |
| **Page layout** | List + builder. |
| **Main sections** | Template list; question editor; rating options (0–4 labels); anonymity defaults; versioning. |
| **UI components** | Table, builder, reorder, label editor, preview. |
| **Form fields** | Template name*, questions*, required, rating labels, anonymity default. |
| **Table columns** | Name, Questions, Status, Version, Updated. |
| **Buttons/actions** | Create; duplicate; edit; version; archive. |
| **Filters/search** | Status; search. |
| **Validation** | Unique name+version; at least one question; rating values 0–4 unique; labels required. |
| **Empty state** | "No survey templates." |
| **Loading state** | Skeleton. |
| **Error state** | Invalid labels; in-use version locked. |
| **Navigation** | Use in course survey → PG-42. |
| **Route type** | Independent route; builder page. |

### PG-23 — Report Templates

| Attribute | Specification |
|---|---|
| **Purpose** | Configure report branding, sections, approval fields, and output defaults. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/report-templates` |
| **Sidebar location** | Admin → Report Templates. |
| **Page layout** | List + settings editor + preview. |
| **Main sections** | Template list; section toggles; header/footer; signature/approval fields; preview. |
| **UI components** | Table, toggles, text inputs, preview panel. |
| **Form fields** | Template name*, report type*, sections, branding, approval labels, page numbering. |
| **Table columns** | Name, Report type, Version, Status, Updated. |
| **Buttons/actions** | Create; edit; version; preview; archive. |
| **Filters/search** | Report type; status. |
| **Validation** | Required name/type; section dependencies; version immutable when used. |
| **Empty state** | "No report templates; defaults will be used." |
| **Loading state** | Skeleton. |
| **Error state** | Preview failure; invalid configuration. |
| **Navigation** | Preview → report sample (read-only). |
| **Route type** | Independent route; preview panel. |

### PG-24 — Audit Logs

| Attribute | Specification |
|---|---|
| **Purpose** | Search attributable changes for compliance and troubleshooting. |
| **Accessible roles** | ADMIN (institution); HOD (department scope); FACULTY (own actions). |
| **Route** | `/admin/audit-logs` |
| **Sidebar location** | Admin → Audit Logs (HOD/faculty access via equivalent scoped route). |
| **Page layout** | Filter bar + table + detail drawer. |
| **Main sections** | Filters; log table; before/after detail; export. |
| **UI components** | Date range, selects, search, table, diff viewer, drawer, export button. |
| **Form fields** | Filter fields only. |
| **Table columns** | Time, Actor, Action, Entity, Entity ID, Course (if any), Result, Correlation ID. |
| **Buttons/actions** | Apply filters; reset; view detail; export CSV (audited). |
| **Filters/search** | Actor, action, entity type, date range, course, correlation ID. |
| **Validation** | Date range valid; max range enforced; export permission. |
| **Empty state** | "No audit events match." |
| **Loading state** | Table skeleton. |
| **Error state** | Load error; export failure; scope denied. |
| **Navigation** | Detail drawer; entity link → relevant page. |
| **Route type** | Independent route; detail drawer. |

### PG-25 — Background Jobs

| Attribute | Specification |
|---|---|
| **Purpose** | Monitor imports, calculations, and export jobs; inspect failures. |
| **Accessible roles** | ADMIN; FACULTY sees own/assigned jobs. |
| **Route** | `/admin/jobs` |
| **Sidebar location** | Admin → Jobs. |
| **Page layout** | Status summary cards + filter bar + table + detail drawer. |
| **Main sections** | Queue health; job table; failure detail; retry/download. |
| **UI components** | Cards, table, status badge, progress bar, drawer, retry button. |
| **Form fields** | — |
| **Table columns** | Job ID, Type, Course/Scope, Status, Progress, Started, Duration, Requested by, Actions. |
| **Buttons/actions** | Retry (if safe/idempotent); cancel; download; view error. |
| **Filters/search** | Type, status, date range, user. |
| **Validation** | Retry only for idempotent job types; cancel only queued/running. |
| **Empty state** | "No jobs." |
| **Loading state** | Auto-refresh indicator. |
| **Error state** | Job failure detail with correlation ID. |
| **Navigation** | Download → file; course → PG-18. |
| **Route type** | Independent route; detail drawer. |

### PG-26 — System Health and Backups

| Attribute | Specification |
|---|---|
| **Purpose** | Operational visibility into service health, storage, backups, and retention. |
| **Accessible roles** | ADMIN. |
| **Route** | `/admin/system` |
| **Sidebar location** | Admin → System. |
| **Page layout** | Health cards; backup table; storage usage; maintenance actions. |
| **Main sections** | API/DB/storage/job health; last backup; restore history; storage usage; retention. |
| **UI components** | Status cards, table, progress bars, confirm dialogs. |
| **Form fields** | Backup schedule/retention (if configurable). |
| **Table columns** | Backup, Started, Finished, Size, Status, Retention, Actions. |
| **Buttons/actions** | Run backup (if supported); verify; download manifest; view runbook. |
| **Filters/search** | Date range; status. |
| **Validation** | Destructive restore requires confirmation and elevated authorization. |
| **Empty state** | "No backups recorded." |
| **Loading state** | Card skeletons. |
| **Error state** | Degraded health states with links to runbook. |
| **Navigation** | Runbook (static); audit → PG-24. |
| **Route type** | Independent route. |

## 4. Course Faculty Pages

> All course-scoped routes require an active faculty assignment. A direct URL to an unassigned course returns `403`.

### PG-30 — Faculty Dashboard

| Attribute | Specification |
|---|---|
| **Purpose** | Give faculty a single view of assigned courses, completion status, attainment, and required actions. |
| **Accessible roles** | FACULTY; HOD may see a department variant (PG-60). |
| **Route** | `/dashboard` |
| **Sidebar location** | Dashboard. |
| **Page layout** | Context header (active term); KPI cards; alerts; course completion table; attainment snapshot chart. |
| **Main sections** | Assigned courses; student count; CIE completion; survey response status; CO attainment overview; report state; action-plan state; missing marks/mapping alerts. |
| **UI components** | KPI cards, alert banners, progress bars, table, bar chart, term filter. |
| **Form fields** | — |
| **Table columns** | Course, Section, Students, Assessments complete, Marks complete, Mappings complete, Survey, Attainment, Actions. |
| **Buttons/actions** | Open course; view missing items; run calculation (if allowed); open reports. |
| **Filters/search** | Academic year, semester, search course code/title. |
| **Validation** | — |
| **Empty state** | "No courses assigned for this term" + contact admin note. |
| **Loading state** | Card and table skeletons. |
| **Error state** | Per-widget error with retry. |
| **Navigation** | → PG-32; alert → specific page (PG-39/PG-38/PG-42). |
| **Route type** | Independent route. |

### PG-31 — My Courses

| Attribute | Specification |
|---|---|
| **Purpose** | List all courses assigned to the faculty member across terms. |
| **Accessible roles** | FACULTY. |
| **Route** | `/courses` |
| **Sidebar location** | Courses. |
| **Page layout** | Filter bar + card/table toggle. |
| **Main sections** | Term filters; course list; status/completion; create/open. |
| **UI components** | Search, filters, table, cards, badges, pagination. |
| **Form fields** | — |
| **Table columns** | Code, Title, Department, Year/Sem, Section, Students, Status, Completion, Actions. |
| **Buttons/actions** | Open workspace; view reports; duplicate structure (if allowed). |
| **Filters/search** | Year, semester, department, status; search. |
| **Validation** | — |
| **Empty state** | "No assigned courses." |
| **Loading state** | Table skeleton. |
| **Error state** | Load error with retry. |
| **Navigation** | Row → PG-32. |
| **Route type** | Independent route. |

### PG-32 — Course Workspace

| Attribute | Specification |
|---|---|
| **Purpose** | Central hub for one course offering; entry point to all course work. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId` |
| **Sidebar location** | Courses → Course. |
| **Page layout** | Course header (code/title, term, section, faculty, status, calculation version); summary cards; routed tabs. |
| **Main sections** | Overview; Students; Outcomes; Assessments; Attendance; Survey; CO Attainment; PO/PSO; Reports; Action Plans; Settings. |
| **UI components** | Header, tabs, KPI cards, progress indicators, status badges, dropdown actions. |
| **Form fields** | Settings tab: course-level overrides within policy. |
| **Table columns** | Overview cards and recent activity. |
| **Buttons/actions** | Open tab; run calculation; export; lock/publish (contextual); view audit. |
| **Filters/search** | Term context fixed; internal tab filters. |
| **Validation** | Tab visibility by role; locked course restricts edits. |
| **Empty state** | Setup checklist: add COs → roster → assessments → mappings → marks → survey. |
| **Loading state** | Header + tab skeletons. |
| **Error state** | Course not found/forbidden; tab-level errors. |
| **Navigation** | Tabs → PG-33…PG-52; breadcrumb → PG-30. |
| **Route type** | Layout route with routed tabs (deep-linkable). |

### PG-33 — Course Outcomes

| Attribute | Specification |
|---|---|
| **Purpose** | Define and maintain COs for the course. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/outcomes` |
| **Sidebar location** | Course → Outcomes. |
| **Page layout** | Toolbar + ordered list/table + inline editor. |
| **Main sections** | CO count indicator; CO list; add/edit; reorder; mapping usage summary. |
| **UI components** | Table, inline edit, drag handle, add row, save/cancel, validation badges. |
| **Form fields** | CO code* (e.g., CO1), description*, display order. |
| **Table columns** | Order, Code, Description, Mapped questions, Mapped POs/PSOs, Status. |
| **Buttons/actions** | Add CO; edit; reorder; deactivate (if unused); save. |
| **Filters/search** | — |
| **Validation** | Unique code within course; description required; cannot remove a CO with mappings/results without an approved migration. |
| **Empty state** | "No COs defined" + Add first CO. |
| **Loading state** | Table skeleton. |
| **Error state** | Duplicate code; removal blocked with explanation. |
| **Navigation** | → PG-38 (mapping); → PG-46 (PO mapping). |
| **Route type** | Routed tab. |

### PG-34 — Student Roster

| Attribute | Specification |
|---|---|
| **Purpose** | Manage the enrolled roster for the course. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/students` |
| **Sidebar location** | Course → Students. |
| **Page layout** | Toolbar; import/enroll actions; searchable table; reconciliation panel. |
| **Main sections** | Roster table; add/enroll; bulk import; duplicate warnings; active/inactive; reconciliation. |
| **UI components** | Table, search, filters, import button, enroll modal, status badge, export. |
| **Form fields** | Enroll: USN search*, student; status. |
| **Table columns** | USN, Name, Programme, Status, Assessments entered, Attendance %, Enrolled at, Actions. |
| **Buttons/actions** | Enroll student; import roster; unenroll; deactivate; export roster; reconcile. |
| **Filters/search** | USN/name; status; missing marks. |
| **Validation** | Unique enrolment; USN match; cannot unenroll with locked marks without policy decision; duplicate detection. |
| **Empty state** | "No students enrolled" + Import/Enroll. |
| **Loading state** | Table skeleton. |
| **Error state** | Unknown USN; duplicate; import errors. |
| **Navigation** | Import → PG-41; student report → PG-48; reconciliation → report. |
| **Route type** | Routed tab; enroll modal; import wizard. |

### PG-35 — Assessments

| Attribute | Specification |
|---|---|
| **Purpose** | List and manage assessments for the course. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/assessments` |
| **Sidebar location** | Course → Assessments; global "Assessments". |
| **Page layout** | Toolbar + table + create dialog. |
| **Main sections** | Assessment list by type; status; completion; weights; create. |
| **UI components** | Table, filters, status badges, create dialog, progress bars. |
| **Form fields** | Create: name*, type*, date, max marks*, category, weight. |
| **Table columns** | Name, Type, Date, Max marks, Weight, Questions, Mapped %, Marks entered %, Status, Actions. |
| **Buttons/actions** | Create; open editor; duplicate; publish; lock; view marks. |
| **Filters/search** | Type, status; search name. |
| **Validation** | Required fields; max marks > 0; weight range; unique name within course. |
| **Empty state** | "No assessments" + Create from template. |
| **Loading state** | Table skeleton. |
| **Error state** | Create/save errors; publish validation errors. |
| **Navigation** | → PG-36; → PG-39; template → PG-21 (read-only). |
| **Route type** | Routed tab; create dialog. |

### PG-36 — Assessment Editor

| Attribute | Specification |
|---|---|
| **Purpose** | Configure assessment metadata, structure, choice groups, mapping, and publish readiness. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/assessments/:assessmentId` |
| **Sidebar location** | Course → Assessments → Editor. |
| **Page layout** | Header with status/save state; stepper (Details → Questions → Choice Groups → CO Mapping → Review & Publish); sticky action bar. |
| **Main sections** | Metadata; questions; choice groups; mapping summary; validation checklist; publish. |
| **UI components** | Stepper, form, editable table, drag/reorder, numeric inputs, group builder, validation list, confirm modal. |
| **Form fields** | Name*, type*, date, max marks*, category, weight, attendance fields, choice rules. |
| **Table columns** | Questions: order, label, max marks, parent, CO(s), group, status. |
| **Buttons/actions** | Save draft; next/back; add question; add group; validate; publish; preview total. |
| **Filters/search** | — |
| **Validation** | All step validations; total consistency; unmapped questions; group membership; max marks; locked after publish. |
| **Empty state** | "Add your first question." |
| **Loading state** | Step skeleton. |
| **Error state** | Step-level errors; publish blocked with linked issues; save conflict. |
| **Navigation** | Steps stay in editor; → PG-38; → PG-39 after publish; back → PG-35. |
| **Route type** | Independent route with workflow steps (each step deep-linkable). |

### PG-37 — Questions and Choice Groups (Assessment Step)

| Attribute | Specification |
|---|---|
| **Purpose** | Build the question/sub-question tree and best-of/choice rules. |
| **Accessible roles** | FACULTY (assigned). |
| **Route** | `/courses/:courseId/assessments/:assessmentId/questions` (step route) |
| **Sidebar location** | Within assessment editor. |
| **Page layout** | Two panes: question tree (left) and question/group detail (right). |
| **Main sections** | Question list; sub-questions; max marks; choice group assignment; group rule; live total. |
| **UI components** | Tree, inline form, numeric input, group selector, rule selector, total preview, validation badges. |
| **Form fields** | Label*, sequence*, max marks*, parent, CO (optional here), group*, option label. |
| **Table columns** | Order, Label, Max, Group, Option, CO, Validation. |
| **Buttons/actions** | Add question; add sub-question; duplicate; delete; reorder; add group; save. |
| **Filters/search** | — |
| **Validation** | Unique labels; max > 0; group rule compatible with member count; total within declared max; no orphan sub-questions. |
| **Empty state** | "No questions yet." |
| **Loading state** | Pane skeleton. |
| **Error state** | Invalid group; total mismatch warning; delete blocked if marks exist. |
| **Navigation** | Next → PG-38; back → editor details. |
| **Route type** | Workflow step (routed). |

### PG-38 — CO Mapping (Assessment)

| Attribute | Specification |
|---|---|
| **Purpose** | Map every question/sub-question to one or more COs and verify coverage. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/assessments/:assessmentId/co-mapping` |
| **Sidebar location** | Course → CO Mapping; global "CO Mapping". |
| **Page layout** | Coverage summary header; mapping matrix/table; unmapped panel; history drawer. |
| **Main sections** | Coverage (mapped max / total max); question→CO matrix; unmapped questions; multiple-mapping policy indicator; version history. |
| **UI components** | Table with CO checkboxes/selects, coverage bar, warning list, save bar, history drawer. |
| **Form fields** | Per question: CO selection (single or multi per policy). |
| **Table columns** | Question, Max marks, CO1…COn, Mapped CO(s), Status. |
| **Buttons/actions** | Save mapping; map all; clear; view history; validate. |
| **Filters/search** | Show unmapped only; search question. |
| **Validation** | CO exists; multi-map only if policy allows; duplicate mapping avoided; no marks edit while locked. |
| **Empty state** | "No questions to map." |
| **Loading state** | Matrix skeleton. |
| **Error state** | Unmapped block; policy violation; save conflict. |
| **Navigation** | → PG-39 (marks); → PG-44 (attainment); history drawer. |
| **Route type** | Independent route/step. |

### PG-39 — Marks Entry

| Attribute | Specification |
|---|---|
| **Purpose** | Enter, validate, save, submit, and lock student marks efficiently. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/assessments/:assessmentId/marks` |
| **Sidebar location** | Marks Entry. |
| **Page layout** | Assessment header (type, max, status, save state); toolbar; spreadsheet grid; footer totals/legend; side panel for cell detail. |
| **Main sections** | Roster grid; question columns; computed total; attendance columns (if applicable); validation summary; save/submit/lock; import; export. |
| **UI components** | Virtualized grid, sticky USN/name columns, editable cells, status cell (entered/absent/withheld/exempt), keyboard help, dirty indicator, toasts, confirm dialogs, filter. |
| **Form fields** | Mark per question (numeric); status per student; bulk paste area; attendance attended/conducted (if configured). |
| **Table columns** | USN (sticky), Name (sticky), Q1a…Qn (editable), Total (computed), Max (computed), Attendance % (computed, if configured), Entry status, Row actions. |
| **Buttons/actions** | Save; autosave toggle; import marks; export template; validate; submit; lock; undo; clear selection; view audit. |
| **Filters/search** | USN/name; show only missing/invalid; status. |
| **Validation** | Numeric; ≥ 0; ≤ question max; absent/withheld/exempt vs mark exclusivity; attended ≤ conducted; total consistency; no silent overwrite. |
| **Empty state** | "No students enrolled" or "No questions configured" with links to fix. |
| **Loading state** | Grid skeleton; per-cell saving indicator; overall save status. |
| **Error state** | Row/cell error markers; save failure retains edits with retry; conflict dialog with reload/merge; lock conflict. |
| **Navigation** | → PG-38 (mapping); → PG-44 (run/view attainment); → PG-41 (import); back → PG-35. |
| **Route type** | Independent route (desktop/tablet optimized). |

### PG-40 — Attendance

| Attribute | Specification |
|---|---|
| **Purpose** | Record classes conducted/attended and review attendance percentages. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/attendance` |
| **Sidebar location** | Course → Attendance. |
| **Page layout** | Summary cards; editable grid; validation summary. |
| **Main sections** | Conducted total; per-student attended; percentage; class-level summary; save. |
| **UI components** | Numeric grid, sticky student columns, summary cards, inline validation, save bar. |
| **Form fields** | Classes conducted (course-level or per assessment); classes attended per student. |
| **Table columns** | USN, Name, Conducted, Attended, Percentage, Status, Actions. |
| **Buttons/actions** | Save; fill conducted; clear; export; view audit. |
| **Filters/search** | USN/name; below-threshold filter. |
| **Validation** | Integers ≥ 0; attended ≤ conducted; conducted > 0 for percentage; missing handled safely. |
| **Empty state** | "No students enrolled." |
| **Loading state** | Grid skeleton. |
| **Error state** | Inline errors; save conflict; division-by-zero handled as N/A. |
| **Navigation** | → PG-39; → PG-44. |
| **Route type** | Routed tab/independent route. |

### PG-41 — Import Center

| Attribute | Specification |
|---|---|
| **Purpose** | Import rosters, marks, mappings, and legacy workbook data with a safe preview. |
| **Accessible roles** | FACULTY (assigned); ADMIN (institution); HOD read-only. |
| **Route** | `/courses/:courseId/import` (admin variant `/admin/import`) |
| **Sidebar location** | Import/Export. |
| **Page layout** | Stepper: Upload → Map → Preview → Confirm → Result; job status panel. |
| **Main sections** | File selection; sheet/column mapping; validation preview; error/warning list; confirm; import summary. |
| **UI components** | Dropzone, stepper, mapping selects, preview table, error table, progress, download error report. |
| **Form fields** | File*, import type*, sheet, column mapping, duplicate policy (per approved rules). |
| **Table columns** | Preview: row, USN, name, values, status, messages. |
| **Buttons/actions** | Upload; map; validate; confirm import; cancel; download errors; view job. |
| **Filters/search** | Errors only; warnings only. |
| **Validation** | File type/size; supported layout; duplicate USN; unknown student; negative/over-max marks; missing mapping; formula-only cells. |
| **Empty state** | "No file selected." |
| **Loading state** | Upload/validation progress; async job status. |
| **Error state** | Blocking errors prevent confirm; failed job shows reason + correlation ID; rollback guaranteed. |
| **Navigation** | Success → PG-39/PG-34; job → PG-25. |
| **Route type** | Independent route with wizard steps. |

### PG-42 — Survey Builder

| Attribute | Specification |
|---|---|
| **Purpose** | Create and publish the course-end survey. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/surveys` |
| **Sidebar location** | Survey. |
| **Page layout** | Survey list + editor; settings panel; question builder; publish panel. |
| **Main sections** | Survey settings (title, window, anonymity); questions; rating scale; CO association (if approved); preview; publish/close. |
| **UI components** | Form, question builder, reorder, toggles, preview modal, publish confirm. |
| **Form fields** | Title*, instructions, opens/closes*, anonymous*, questions*, required, rating labels, CO association. |
| **Table columns** | Survey list: title, window, responses, status, actions. Questions: order, text, CO, required. |
| **Buttons/actions** | Create; save draft; preview; publish; close; duplicate; delete draft. |
| **Filters/search** | Status. |
| **Validation** | Window valid; at least one question; rating labels valid; cannot edit published questions (versioning required). |
| **Empty state** | "No survey yet" + Create. |
| **Loading state** | Builder skeleton. |
| **Error state** | Invalid window; publish failure; edit-after-publish blocked. |
| **Navigation** | → PG-43 after publish; preview modal. |
| **Route type** | Routed tab; editor. |

### PG-43 — Survey Analytics

| Attribute | Specification |
|---|---|
| **Purpose** | Review response counts, rating distributions, response rate, and indirect attainment. |
| **Accessible roles** | FACULTY (assigned); HOD (dept aggregate); ADMIN read-only. |
| **Route** | `/courses/:courseId/surveys/:surveyId/analytics` |
| **Sidebar location** | Survey → Analytics. |
| **Page layout** | KPI header; response-rate card; per-question distribution charts; attainment table; export. |
| **Main sections** | Response count/rate; distribution per question; percentage; level; Q6 rule note; export. |
| **UI components** | KPI cards, stacked bars, table, badges, export button, empty state. |
| **Form fields** | — |
| **Table columns** | Question, 0, 1, 2, 3, 4, Total, % (rule), Level. |
| **Buttons/actions** | Refresh; export; close survey; view calculation. |
| **Filters/search** | Question; CO (if mapped). |
| **Validation** | — |
| **Empty state** | "No responses yet" with response-rate guidance. |
| **Loading state** | Chart skeletons. |
| **Error state** | Analytics unavailable; calculation pending. |
| **Navigation** | → PG-44; → PG-52. |
| **Route type** | Independent route. |

### PG-44 — CO Attainment Dashboard

| Attribute | Specification |
|---|---|
| **Purpose** | Show formative, summative, direct, indirect, and final CO attainment with targets and evidence. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); ADMIN read-only. |
| **Route** | `/courses/:courseId/attainment/co` |
| **Sidebar location** | CO Attainment. |
| **Page layout** | Run header (status, timestamp, policy version); KPI cards; CO table; charts; drill-down drawer. |
| **Main sections** | Calculation status/run selector; CO table; target comparison; distribution/heatmap; weak COs; evidence drill-down; export. |
| **UI components** | KPI cards, table with level badges, bar chart, heatmap, drawer, run selector, calculate button. |
| **Form fields** | Run calculation (confirm); filters; target display. |
| **Table columns** | CO, Formative %, Level, Summative %, Level, Direct, Indirect, Final, Target, Status, Evidence. |
| **Buttons/actions** | Run calculation; view run history; drill down; export; create action plan. |
| **Filters/search** | Run/version; CO; below-target only. |
| **Validation** | Requires complete data/mappings per policy; stale indicator if inputs changed. |
| **Empty state** | "No calculation yet" + Run (with prerequisites checklist). |
| **Loading state** | Calculation progress; table skeleton. |
| **Error state** | Calculation failed with trace; stale results banner; no approved run. |
| **Navigation** | → PG-51 (action plan); → PG-45; → PG-49 (report); evidence drawer. |
| **Route type** | Independent route. |

### PG-45 — PO/PSO Attainment

| Attribute | Specification |
|---|---|
| **Purpose** | Show direct and indirect PO/PSO attainment from CO results and the mapping matrix. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); ADMIN read-only. |
| **Route** | `/courses/:courseId/attainment/po-pso` |
| **Sidebar location** | PO/PSO. |
| **Page layout** | Run header; tabs Direct / Indirect; summary cards; attainment table; matrix reference; charts; export. |
| **Main sections** | PO table; PSO table; weighted sum; max weight; percentage; grade; average mapping weight; target status. |
| **UI components** | Tabs, KPI cards, table, bar/heatmap, tooltip definitions, export. |
| **Form fields** | — |
| **Table columns** | Outcome, Weighted sum, Max weight, %, Avg mapping weight, Grade, Target, Status. |
| **Buttons/actions** | Switch mode; view matrix; export; drill down; run calculation. |
| **Filters/search** | PO/PSO; below-target only. |
| **Validation** | Requires CO results and mappings; zero max weight handled. |
| **Empty state** | "Map COs to POs/PSOs first" + link. |
| **Loading state** | Table/chart skeleton. |
| **Error state** | Missing CO run; mapping invalid; calculation failure. |
| **Navigation** | → PG-46; → PG-44; → PG-49. |
| **Route type** | Independent route with tabs. |

### PG-46 — CO–PO/PSO Mapping

| Attribute | Specification |
|---|---|
| **Purpose** | Maintain the CO-to-PO/PSO mapping strengths used for PO/PSO attainment. |
| **Accessible roles** | FACULTY (assigned); HOD/ADMIN read-only. |
| **Route** | `/courses/:courseId/po-mapping` |
| **Sidebar location** | PO/PSO → Mapping. |
| **Page layout** | Toolbar; matrix grid; legend; coverage summary; history drawer; save bar. |
| **Main sections** | CO rows × PO/PSO columns; strength 0–3; coverage; history. |
| **UI components** | Editable matrix (select/number), legend, validation badges, save bar, history drawer. |
| **Form fields** | Strength per CO–PO and CO–PSO (0–3). |
| **Table columns** | CO, PO1…PO12, PSO1…PSO3, Mapped count. |
| **Buttons/actions** | Save; clear row/column; import/export; view history; validate. |
| **Filters/search** | Show mapped only; PO/PSO group. |
| **Validation** | Integer 0–3; no duplicate cell; locked after approval unless revision. |
| **Empty state** | "No COs/POs defined." |
| **Loading state** | Matrix skeleton. |
| **Error state** | Invalid strength; save conflict; locked mapping. |
| **Navigation** | → PG-45; export → PG-52. |
| **Route type** | Independent route. |

### PG-47 — Student Reports

| Attribute | Specification |
|---|---|
| **Purpose** | Select students and generate individual performance reports. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); ADMIN read-only. |
| **Route** | `/courses/:courseId/reports/students` |
| **Sidebar location** | Student Reports. |
| **Page layout** | Filter bar; roster table with report status; bulk actions; export panel. |
| **Main sections** | Student list; report availability; generate; download; bulk export. |
| **UI components** | Table, checkboxes, search, status badges, export buttons. |
| **Form fields** | Report options (include question detail, include attendance, comments). |
| **Table columns** | USN, Name, CO data status, Report status, Generated at, Actions. |
| **Buttons/actions** | Generate selected; download; bulk export; preview. |
| **Filters/search** | USN/name; missing data; report state. |
| **Validation** | Only published/approved data included; require calculation run. |
| **Empty state** | "No students/reports." |
| **Loading state** | Generation progress. |
| **Error state** | Missing calculation; export failure. |
| **Navigation** | Row → PG-48; export → PG-52. |
| **Route type** | Routed tab. |

### PG-48 — Student Report Detail

| Attribute | Specification |
|---|---|
| **Purpose** | View one student's complete performance report and drill into evidence. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); STUDENT (own, published); ADMIN read-only. |
| **Route** | `/courses/:courseId/reports/students/:studentId` |
| **Sidebar location** | Student Reports → Detail. |
| **Page layout** | Printable report layout; metadata header; score sections; CO table; attendance; comments; export bar. |
| **Main sections** | Identity/course; CIE/question scores; assignments; attendance; CO earned/max/%/level; weak COs; faculty comments; version/timestamp. |
| **UI components** | Description lists, tables, badges, print/export buttons, comment editor (faculty). |
| **Form fields** | Faculty comments (if permitted). |
| **Table columns** | Question marks; CO summary; assessment summary. |
| **Buttons/actions** | Print; export PDF/XLSX; add/edit comment; back. |
| **Filters/search** | — |
| **Validation** | Read-only when published; comments audited. |
| **Empty state** | "Report not generated yet." |
| **Loading state** | Report skeleton. |
| **Error state** | Not found/forbidden; calculation missing; export failure. |
| **Navigation** | Back → PG-47; export → PG-52. |
| **Route type** | Independent route. |

### PG-49 — Course Report

| Attribute | Specification |
|---|---|
| **Purpose** | Consolidated course report for review: CIE summary, CO/PO/PSO attainment, survey, action plan status. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); ADMIN read-only. |
| **Route** | `/courses/:courseId/reports/course` |
| **Sidebar location** | Student Reports → Course Report. |
| **Page layout** | Printable report; section navigation; metadata; approval block; export bar. |
| **Main sections** | Course metadata; CIE summary; CO attainment; PO/PSO; CES; action plan; signatures/approval. |
| **UI components** | Section nav, tables, charts, status badges, print/export. |
| **Form fields** | Report notes (if permitted). |
| **Table columns** | CIE summary; CO table; PO/PSO table; survey table. |
| **Buttons/actions** | Print; export; submit for review (if workflow); view run. |
| **Filters/search** | Section jump. |
| **Validation** | Requires approved/latest calculation; version recorded. |
| **Empty state** | "Calculate attainment to generate this report." |
| **Loading state** | Report skeleton. |
| **Error state** | Missing data; export failure. |
| **Navigation** | → PG-44/PG-45; submit → PG-62 (HOD queue). |
| **Route type** | Independent route. |

### PG-50 — Action Plans

| Attribute | Specification |
|---|---|
| **Purpose** | List course action plans and their review status. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); ADMIN read-only. |
| **Route** | `/courses/:courseId/action-plans` |
| **Sidebar location** | Action Plans. |
| **Page layout** | Toolbar; plan table; status summary; create. |
| **Main sections** | Current plan; previous plans; status; owner; due date; review comments. |
| **UI components** | Table, status badges, filters, create button. |
| **Form fields** | Create: title/cycle. |
| **Table columns** | Plan, Cycle, Status, Gaps, Owner, Due, Submitted, Reviewed by, Actions. |
| **Buttons/actions** | Create; open; submit; withdraw draft; view review. |
| **Filters/search** | Status, cycle. |
| **Validation** | One active plan per course/cycle (policy); submit requires required fields. |
| **Empty state** | "No action plan" + Generate from attainment. |
| **Loading state** | Table skeleton. |
| **Error state** | Load error; duplicate plan. |
| **Navigation** | → PG-51; → PG-62. |
| **Route type** | Routed tab. |

### PG-51 — Action Plan Editor

| Attribute | Specification |
|---|---|
| **Purpose** | Draft, edit, and submit observations and actions for below-target outcomes. |
| **Accessible roles** | FACULTY (assigned); HOD (read-only/review via PG-63). |
| **Route** | `/courses/:courseId/action-plans/:planId` |
| **Sidebar location** | Action Plans → Editor. |
| **Page layout** | Header with status; gap table; observation editor; actions table; review panel; sticky submit bar. |
| **Main sections** | Course metadata; target vs attainment; gap; system draft; faculty edits; suggested interventions; owner/due/status; previous-cycle reference; submit. |
| **UI components** | Table, rich/plain text area, suggestion chips, add-action rows, date picker, status select, diff/history, submit confirm. |
| **Form fields** | Observation*; proposed action*; owner*; due date*; status; evidence; action taken/change observed (next cycle). |
| **Table columns** | Outcome, Target, Attainment, Gap, Observation, Action, Owner, Due, Status. |
| **Buttons/actions** | Generate draft; save; add action; remove action; submit; view history; compare previous cycle. |
| **Filters/search** | Outcome type. |
| **Validation** | Gap units consistent; required fields; due date not before cycle; no auto-finalized AI text; submit locks draft. |
| **Empty state** | "No gaps detected" or "Generate draft." |
| **Loading state** | Editor skeleton; draft generation progress. |
| **Error state** | Draft generation failed; submit blocked; review conflict. |
| **Navigation** | Submit → PG-62; back → PG-50. |
| **Route type** | Independent route. |

### PG-52 — Export Center

| Attribute | Specification |
|---|---|
| **Purpose** | Generate and download course/student/assessment reports in PDF, XLSX, CSV, and print. |
| **Accessible roles** | FACULTY (assigned); HOD (dept); ADMIN (institution). |
| **Route** | `/courses/:courseId/exports` |
| **Sidebar location** | Import/Export → Export Center. |
| **Page layout** | Report-type cards; options panel; job queue; download list. |
| **Main sections** | Report selection; scope; format; options; generate; job status; recent exports. |
| **UI components** | Cards/radio group, scope selector, format select, generate button, job table, download links. |
| **Form fields** | Report type*; scope*; format*; include question detail; include comments. |
| **Table columns** | Export, Type, Scope, Format, Status, Requested, Version, Actions. |
| **Buttons/actions** | Generate; download; delete own export (if policy); refresh. |
| **Filters/search** | Report type; status. |
| **Validation** | Requires calculation snapshot for attainment reports; format/scope compatibility. |
| **Empty state** | "No exports yet." |
| **Loading state** | Job progress. |
| **Error state** | Generation failed; download expired. |
| **Navigation** | Job → PG-25; download → file. |
| **Route type** | Independent route. |

## 5. HOD / Department Reviewer Pages

> All HOD routes are limited to authorized departments. Cross-department IDs return `403`.

### PG-60 — HOD Dashboard

| Attribute | Specification |
|---|---|
| **Purpose** | Department-level overview of course progress, attainment, and pending reviews. |
| **Accessible roles** | HOD. |
| **Route** | `/hod` |
| **Sidebar location** | HOD → Dashboard. |
| **Page layout** | Context header (department, term); KPI cards; completion heatmap; review queue preview; alerts. |
| **Main sections** | Courses in department; faculty; completion; pending reviews; below-target COs; survey response; missing data alerts. |
| **UI components** | KPI cards, heatmap/table, progress bars, alert list, charts. |
| **Form fields** | — |
| **Table columns** | Course, Faculty, Marks %, Mappings %, Survey %, Attainment status, Review state, Actions. |
| **Buttons/actions** | Open course (read-only); open review; export department report; filter. |
| **Filters/search** | Academic year, semester, department (if multiple), status. |
| **Validation** | — |
| **Empty state** | "No courses in this department for the term." |
| **Loading state** | Card/table skeletons. |
| **Error state** | Scope error; widget-level retry. |
| **Navigation** | → PG-61, PG-62, PG-64, PG-65. |
| **Route type** | Independent route. |

### PG-61 — Department Courses

| Attribute | Specification |
|---|---|
| **Purpose** | Browse all courses in the HOD's department with completion and attainment status. |
| **Accessible roles** | HOD. |
| **Route** | `/hod/courses` |
| **Sidebar location** | HOD → Courses. |
| **Page layout** | Filter bar + table. |
| **Main sections** | Course list; faculty; completion; attainment; review state. |
| **UI components** | Table, filters, status badges, export. |
| **Form fields** | — |
| **Table columns** | Code, Title, Faculty, Students, CIE %, CO/PO status, Survey %, Review, Actions. |
| **Buttons/actions** | Open read-only course; export; request update (notification). |
| **Filters/search** | Term, semester, section, status; search. |
| **Validation** | — |
| **Empty state** | "No courses." |
| **Loading state** | Table skeleton. |
| **Error state** | Load error with retry. |
| **Navigation** | → PG-32 (read-only) or PG-18; → PG-64. |
| **Route type** | Independent route. |

### PG-62 — Review Queue

| Attribute | Specification |
|---|---|
| **Purpose** | List submitted reports/action plans awaiting HOD decision. |
| **Accessible roles** | HOD. |
| **Route** | `/hod/reviews` |
| **Sidebar location** | HOD → Reviews. |
| **Page layout** | Tabs (Pending, Returned, Approved); filter bar; table. |
| **Main sections** | Pending reviews; status; submission time; faculty; course; item type. |
| **UI components** | Tabs, table, status badges, filters, pagination. |
| **Form fields** | — |
| **Table columns** | Item, Type (CO report/PO report/action plan), Course, Faculty, Submitted, Age, Status, Actions. |
| **Buttons/actions** | Open review; bulk claim (optional); filter. |
| **Filters/search** | Type, course, faculty, date, status. |
| **Validation** | — |
| **Empty state** | "No pending reviews." |
| **Loading state** | Table skeleton. |
| **Error state** | Load error; scope denial. |
| **Navigation** | Row → PG-63. |
| **Route type** | Independent route with tabs. |

### PG-63 — Review Detail

| Attribute | Specification |
|---|---|
| **Purpose** | Inspect a submitted item and approve or return it with comments. |
| **Accessible roles** | HOD (not the author). |
| **Route** | `/hod/reviews/:itemType/:itemId` |
| **Sidebar location** | HOD → Reviews → Detail. |
| **Page layout** | Two panes: submitted content/report (left) and review panel (right); sticky action bar. |
| **Main sections** | Item metadata; report/plan content; calculation version; evidence; comments; decision. |
| **UI components** | Document viewer, data tables, comment box, approve/return buttons, confirm modal, history. |
| **Form fields** | Review comment* (required on return); decision*. |
| **Table columns** | Evidence tables (CO/PO values) as relevant. |
| **Buttons/actions** | Approve; return for revision; add comment; download; back. |
| **Filters/search** | — |
| **Validation** | Comment required on return; cannot approve own submission; cannot review with no calculation version. |
| **Empty state** | — |
| **Loading state** | Viewer skeleton. |
| **Error state** | Not found/forbidden; already reviewed conflict. |
| **Navigation** | Decision → PG-62 with toast; notify faculty. |
| **Route type** | Independent route. |

### PG-64 — Department Attainment

| Attribute | Specification |
|---|---|
| **Purpose** | Aggregate CO/PO/PSO attainment across department courses. |
| **Accessible roles** | HOD; ADMIN read-only. |
| **Route** | `/hod/attainment` |
| **Sidebar location** | HOD → Attainment. |
| **Page layout** | Filters; KPI cards; course comparison table; heatmap; drill-down. |
| **Main sections** | Department averages; below-target COs; course comparison; PO/PSO summary; trends (if history); export. |
| **UI components** | KPI cards, table, heatmap, bar chart, filters, export. |
| **Form fields** | — |
| **Table columns** | Course, COs below target, Avg formative, Avg summative, Avg direct, Avg indirect, Avg final, Status. |
| **Buttons/actions** | Filter; drill into course; export. |
| **Filters/search** | Term, semester, section, outcome type. |
| **Validation** | Only approved/latest runs; aggregates labelled. |
| **Empty state** | "No calculated courses." |
| **Loading state** | Chart/table skeletons. |
| **Error state** | Partial data warning; load error. |
| **Navigation** | → PG-44 (read-only course); → PG-52 exports. |
| **Route type** | Independent route. |

### PG-65 — Completion Monitor

| Attribute | Specification |
|---|---|
| **Purpose** | Track outstanding academic tasks per course/faculty. |
| **Accessible roles** | HOD. |
| **Route** | `/hod/completion` |
| **Sidebar location** | HOD → Completion. |
| **Page layout** | Summary cards; filter bar; matrix table. |
| **Main sections** | Missing marks; missing mappings; unpublished surveys; uncalculated courses; unsubmitted plans. |
| **UI components** | Cards, table, progress bars, status badges, export. |
| **Form fields** | — |
| **Table columns** | Course, Faculty, Marks, Mappings, Survey, Calculation, Report, Plan, Last activity, Actions. |
| **Buttons/actions** | Filter; notify faculty; export. |
| **Filters/search** | Term, completion type, faculty. |
| **Validation** | — |
| **Empty state** | "All tasks complete." |
| **Loading state** | Skeleton. |
| **Error state** | Load error; partial data warning. |
| **Navigation** | → relevant course page (read-only); notification action. |
| **Route type** | Independent route. |

---

## 6. Student Pages (Optional — Pending OQ-11)

> These pages exist only if Student access is approved for the first release. Until then, the routes are absent and survey participation is handled per institution policy.

### PG-70 — Student Dashboard

| Attribute | Specification |
|---|---|
| **Purpose** | Show the student's enrolled courses and published status. |
| **Accessible roles** | STUDENT. |
| **Route** | `/student` |
| **Sidebar location** | Student → Dashboard. |
| **Page layout** | Welcome header; enrolled-course cards; published results summary; pending surveys. |
| **Main sections** | Courses; published marks; reports; surveys. |
| **UI components** | Cards, status badges, list, empty state. |
| **Form fields** | — |
| **Table columns** | Course, Faculty, Published marks, Report, Survey status. |
| **Buttons/actions** | Open course; view marks; view report; take survey. |
| **Filters/search** | Term. |
| **Validation** | Only own published data. |
| **Empty state** | "No published results yet." |
| **Loading state** | Card skeleton. |
| **Error state** | Load error; no published data message. |
| **Navigation** | → PG-71, PG-72, PG-73, PG-74. |
| **Route type** | Independent route. |

### PG-71 — My Courses (Student)

| Attribute | Specification |
|---|---|
| **Purpose** | List the student's enrolled courses. |
| **Accessible roles** | STUDENT. |
| **Route** | `/student/courses` |
| **Sidebar location** | Student → Courses. |
| **Page layout** | Term filter + cards/table. |
| **Main sections** | Course list; faculty; published state. |
| **UI components** | Cards/table, badges. |
| **Form fields** | — |
| **Table columns** | Code, Title, Faculty, Term, Marks published, Report available. |
| **Buttons/actions** | Open course; view report. |
| **Filters/search** | Term. |
| **Validation** | Self-scope. |
| **Empty state** | "No enrolled courses." |
| **Loading state** | Skeleton. |
| **Error state** | Load error. |
| **Navigation** | → PG-72/PG-73. |
| **Route type** | Independent route. |

### PG-72 — My Marks

| Attribute | Specification |
|---|---|
| **Purpose** | View own published CIE marks, attendance, and CO performance. |
| **Accessible roles** | STUDENT. |
| **Route** | `/student/courses/:courseId/marks` |
| **Sidebar location** | Student → Course → Marks. |
| **Page layout** | Summary cards; assessment tables; CO table; attendance. |
| **Main sections** | CIE scores; question-level (if policy permits); attendance; CO earned/max/%; feedback. |
| **UI components** | Description lists, tables, badges, chart. |
| **Form fields** | — |
| **Table columns** | Assessment, Max, Obtained, %; CO, Earned, Max, %, Level. |
| **Buttons/actions** | View report; download (if permitted). |
| **Filters/search** | — |
| **Validation** | Only published data; no drafts. |
| **Empty state** | "Marks not published yet." |
| **Loading state** | Skeleton. |
| **Error state** | Forbidden; not published. |
| **Navigation** | → PG-73. |
| **Route type** | Independent route. |

### PG-73 — My Report

| Attribute | Specification |
|---|---|
| **Purpose** | View/download own published performance report. |
| **Accessible roles** | STUDENT. |
| **Route** | `/student/courses/:courseId/report` |
| **Sidebar location** | Student → Course → Report. |
| **Page layout** | Printable report. |
| **Main sections** | Same content as PG-48, restricted to own published data; no internal comments. |
| **UI components** | Report layout, print/download. |
| **Form fields** | — |
| **Table columns** | Assessment and CO tables. |
| **Buttons/actions** | Print; download. |
| **Filters/search** | — |
| **Validation** | Published/approved only. |
| **Empty state** | "Report not available." |
| **Loading state** | Report skeleton. |
| **Error state** | Forbidden; not published. |
| **Navigation** | Back → PG-70. |
| **Route type** | Independent route. |

### PG-74 — Course End Survey (Student)

| Attribute | Specification |
|---|---|
| **Purpose** | Submit the course-end survey. |
| **Accessible roles** | STUDENT. |
| **Route** | `/student/surveys/:surveyId` |
| **Sidebar location** | Student → Surveys (or notification link). |
| **Page layout** | Single-column form; progress; submit confirmation. |
| **Main sections** | Survey instructions; rating questions; optional comment (if configured); submit. |
| **UI components** | Radio/rating group, progress, submit, confirmation, anonymity notice. |
| **Form fields** | Rating per question (0–4)*; optional comment. |
| **Table columns** | — |
| **Buttons/actions** | Submit; save draft (if supported); cancel. |
| **Filters/search** | — |
| **Validation** | Required questions; rating in range; one submission; window open; duplicate blocked. |
| **Empty state** | — |
| **Loading state** | Form skeleton. |
| **Error state** | Closed survey; already submitted; validation errors. |
| **Navigation** | Success → PG-70 with confirmation; no identity shown in anonymous mode. |
| **Route type** | Independent route. |

---

## 7. Common Pages

### PG-80 — Profile

| Attribute | Specification |
|---|---|
| **Purpose** | View and update own profile and password. |
| **Accessible roles** | All authenticated. |
| **Route** | `/profile` |
| **Sidebar location** | Profile menu. |
| **Page layout** | Two sections: profile details; security. |
| **Main sections** | Name/contact; roles (read-only); department (read-only); password change; MFA (if enabled). |
| **UI components** | Form, read-only fields, password form, toggles. |
| **Form fields** | Name, contact, current password, new password, confirm. |
| **Table columns** | Active sessions (optional): device, last active, revoke. |
| **Buttons/actions** | Save; change password; enable/disable MFA; sign out all sessions. |
| **Filters/search** | — |
| **Validation** | Email/contact format; password policy; confirmation match; current password required. |
| **Empty state** | — |
| **Loading state** | Form skeleton. |
| **Error state** | Field errors; wrong current password. |
| **Navigation** | Sign out → `/login`. |
| **Route type** | Independent route. |

### PG-81 — Notifications

| Attribute | Specification |
|---|---|
| **Purpose** | Review system and workflow notifications. |
| **Accessible roles** | All authenticated. |
| **Route** | `/notifications` |
| **Sidebar location** | Header bell → full list. |
| **Page layout** | Filter tabs + list. |
| **Main sections** | Unread/all; type; target link; mark read. |
| **UI components** | Tabs, list, badges, mark-all-read. |
| **Form fields** | — |
| **Table columns** | Time, Type, Message, Course, Read, Action. |
| **Buttons/actions** | Mark read; mark all read; open target. |
| **Filters/search** | Read state; type. |
| **Validation** | Own notifications only. |
| **Empty state** | "No notifications." |
| **Loading state** | List skeleton. |
| **Error state** | Load error. |
| **Navigation** | Target page per notification. |
| **Route type** | Independent route. |

### PG-82 — Error Pages (403 / 404 / 500)

| Attribute | Specification |
|---|---|
| **Purpose** | Explain access/not-found/server errors without leaking data. |
| **Accessible roles** | All. |
| **Route** | `/403`, `/404`, `/500` |
| **Sidebar location** | None (full-page state). |
| **Page layout** | Centered message with icon and actions. |
| **Main sections** | Error title; safe explanation; correlation ID (500); actions. |
| **UI components** | Illustration/icon, text, buttons. |
| **Form fields** | — |
| **Table columns** | — |
| **Buttons/actions** | Go to dashboard; retry; contact support. |
| **Filters/search** | — |
| **Validation** | — |
| **Empty state** | — |
| **Loading state** | — |
| **Error state** | This *is* the error state. |
| **Navigation** | Dashboard; login; retry. |
| **Route type** | Independent routes. |

---

## 8. Recommended Route Map

### 8.1 Public and Common

| Page | Route | Roles | Type |
|---|---|---|---|
| PG-01 Login | `/login` | Public | Route |
| PG-02 Forgot Password | `/forgot-password` | Public | Route |
| PG-03 Reset Password | `/reset-password` | Public (token) | Route |
| PG-80 Profile | `/profile` | All | Route |
| PG-81 Notifications | `/notifications` | All | Route |
| PG-82 Errors | `/403`, `/404`, `/500` | All | Route |

### 8.2 Admin

| Page | Route | Type |
|---|---|---|
| PG-10 Admin Dashboard | `/admin` | Route |
| PG-11 Institution | `/admin/institution` | Route |
| PG-12 Departments & Branches | `/admin/departments` | Route + drawer |
| PG-13 Academic Calendar | `/admin/academic-calendar` | Route + dialogs |
| PG-14 Sections | `/admin/sections` | Route + drawer |
| PG-15 Users & Roles | `/admin/users` | Route + drawer/modal |
| PG-16 Students | `/admin/students` | Route + drawer |
| PG-17 Courses | `/admin/courses` | Route + dialog |
| PG-18 Course Detail | `/admin/courses/:courseId` | Route (tabs) |
| PG-19 Faculty Assignments | `/admin/courses/:courseId/faculty` | Tab route |
| PG-20 Configuration | `/admin/configuration` | Route |
| PG-21 Assessment Templates | `/admin/assessment-templates` | Route |
| PG-22 Survey Templates | `/admin/survey-templates` | Route |
| PG-23 Report Templates | `/admin/report-templates` | Route |
| PG-24 Audit Logs | `/admin/audit-logs` | Route + drawer |
| PG-25 Jobs | `/admin/jobs` | Route + drawer |
| PG-26 System Health | `/admin/system` | Route |

### 8.3 Faculty (Course-Scoped)

| Page | Route | Type |
|---|---|---|
| PG-30 Dashboard | `/dashboard` | Route |
| PG-31 My Courses | `/courses` | Route |
| PG-32 Course Workspace | `/courses/:courseId` | Layout route |
| PG-33 Course Outcomes | `/courses/:courseId/outcomes` | Tab route |
| PG-34 Student Roster | `/courses/:courseId/students` | Tab route |
| PG-35 Assessments | `/courses/:courseId/assessments` | Tab route |
| PG-36 Assessment Editor | `/courses/:courseId/assessments/:assessmentId` | Route + steps |
| PG-37 Questions & Groups | `…/assessments/:assessmentId/questions` | Step route |
| PG-38 CO Mapping | `…/assessments/:assessmentId/co-mapping` | Step route |
| PG-39 Marks Entry | `…/assessments/:assessmentId/marks` | Route |
| PG-40 Attendance | `/courses/:courseId/attendance` | Tab route |
| PG-41 Import Center | `/courses/:courseId/import` | Route + wizard |
| PG-42 Survey Builder | `/courses/:courseId/surveys` | Tab route |
| PG-43 Survey Analytics | `/courses/:courseId/surveys/:surveyId/analytics` | Route |
| PG-44 CO Attainment | `/courses/:courseId/attainment/co` | Route |
| PG-45 PO/PSO Attainment | `/courses/:courseId/attainment/po-pso` | Route (tabs) |
| PG-46 CO–PO/PSO Mapping | `/courses/:courseId/po-mapping` | Route |
| PG-47 Student Reports | `/courses/:courseId/reports/students` | Tab route |
| PG-48 Student Report Detail | `/courses/:courseId/reports/students/:studentId` | Route |
| PG-49 Course Report | `/courses/:courseId/reports/course` | Route |
| PG-50 Action Plans | `/courses/:courseId/action-plans` | Tab route |
| PG-51 Action Plan Editor | `/courses/:courseId/action-plans/:planId` | Route |
| PG-52 Export Center | `/courses/:courseId/exports` | Route |

### 8.4 HOD

| Page | Route | Type |
|---|---|---|
| PG-60 HOD Dashboard | `/hod` | Route |
| PG-61 Department Courses | `/hod/courses` | Route |
| PG-62 Review Queue | `/hod/reviews` | Route (tabs) |
| PG-63 Review Detail | `/hod/reviews/:itemType/:itemId` | Route |
| PG-64 Department Attainment | `/hod/attainment` | Route |
| PG-65 Completion Monitor | `/hod/completion` | Route |

### 8.5 Student (Optional)

| Page | Route | Type |
|---|---|---|
| PG-70 Student Dashboard | `/student` | Route |
| PG-71 My Courses | `/student/courses` | Route |
| PG-72 My Marks | `/student/courses/:courseId/marks` | Route |
| PG-73 My Report | `/student/courses/:courseId/report` | Route |
| PG-74 Survey | `/student/surveys/:surveyId` | Route |

---

## 9. Sidebar Navigation Map

### 9.1 Faculty Sidebar (Spec §6)

```text
Dashboard                → /dashboard
Courses                  → /courses
Students                 → /courses/:courseId/students   (course context)
Assessments              → /courses/:courseId/assessments
Marks Entry              → /courses/:courseId/assessments/:assessmentId/marks
CO Mapping               → /courses/:courseId/assessments/:assessmentId/co-mapping
Survey                   → /courses/:courseId/surveys
CO Attainment            → /courses/:courseId/attainment/co
PO/PSO                   → /courses/:courseId/attainment/po-pso
Student Reports          → /courses/:courseId/reports/students
Action Plans             → /courses/:courseId/action-plans
Import/Export            → /courses/:courseId/import | /courses/:courseId/exports
Settings (read-only)     → /profile
```

When no course is selected, course-scoped items are disabled with a "Select a course" hint or link to `/courses`.

### 9.2 Admin Sidebar

```text
Dashboard
Institution
Departments
Academic Calendar
Sections
Users & Roles
Students
Courses
Assessment Templates
Survey Templates
Report Templates
Configuration
Audit Logs
Jobs
System
```

### 9.3 HOD Sidebar

```text
Dashboard
Department Courses
Reviews
Department Attainment
Completion Monitor
Notifications
```

### 9.4 Student Sidebar (Optional)

```text
Dashboard
My Courses
My Report
Surveys
Profile
```

---

## 10. Navigation Flows

### 10.1 Faculty End-to-End

```mermaid
flowchart TD
    D["PG-30 Dashboard"] --> C["PG-32 Course Workspace"]
    C --> O["PG-33 Outcomes"]
    C --> R["PG-34 Roster"]
    R --> I["PG-41 Import Center"]
    C --> A["PG-35 Assessments"]
    A --> E["PG-36 Editor"]
    E --> Q["PG-37 Questions & Groups"]
    Q --> M["PG-38 CO Mapping"]
    M --> K["PG-39 Marks Entry"]
    K --> AT["PG-44 CO Attainment"]
    C --> S["PG-42 Survey"]
    S --> SA["PG-43 Analytics"]
    AT --> PO["PG-46 PO Mapping"]
    PO --> P["PG-45 PO/PSO Attainment"]
    AT --> RP["PG-47/48/49 Reports"]
    AT --> AP["PG-50/51 Action Plan"]
    AP --> SUB["Submit for review"]
    SUB --> HQ["PG-62 HOD Queue"]
```

### 10.2 HOD Review Flow

```mermaid
flowchart LR
    N["Notification"] --> Q["PG-62 Review Queue"]
    Q --> D["PG-63 Review Detail"]
    D -->|Approve| A["Approved + locked"]
    D -->|Return| R["Revision requested + comment"]
    R --> F["Faculty receives notification"]
    F --> D2["Faculty revises plan/report"]
    D2 --> Q
```

### 10.3 Assessment Builder Steps

```mermaid
flowchart LR
    S1["1 Details"] --> S2["2 Questions"]
    S2 --> S3["3 Choice Groups"]
    S3 --> S4["4 CO Mapping"]
    S4 --> S5["5 Review & Publish"]
    S5 -->|valid| P["Published"]
    S5 -->|invalid| S4
```

---

## 11. Route Type Decisions

| Pattern | Decision | Rationale |
|---|---|---|
| Course workspace | **Routed tabs** | Deep-linkable, preserves course context, supports back/forward. |
| Assessment editor | **Workflow steps as routes** | Long process, validation per step, resumable. |
| Marks grid | **Independent route** | Long-lived workspace; needs full width; supports direct links. |
| Create department/user/course | **Modal or drawer** | Short form; retains list context. |
| Confirm destructive/publish/lock | **Modal** | Explicit acknowledgement. |
| Audit detail | **Drawer** | Read-only, contextual, preserves filters. |
| Review decision | **Independent route** | Needs document + evidence side by side. |
| Report preview | **Independent route** | Printable layout, deep-linkable. |
| Notifications | **Route + header popover** | Preview in popover; full list on route. |
| Import wizard | **Stepper on one route** | Multi-step but single task; job status after commit. |
| CO/PO mapping | **Independent route with matrix** | Large grid; needs full width and history. |

---

## 12. Responsive Behaviour

| Page class | Desktop (≥1280) | Laptop (1024–1279) | Tablet (768–1023) | Mobile (<768) |
|---|---|---|---|---|
| Dashboard | Full grid | Full grid | 2-column cards | 1-column cards |
| Tables | All columns | All columns | Horizontal scroll | Card list or scroll |
| Marks grid | Full grid, sticky IDs | Full grid | Horizontal scroll, sticky IDs | Read-only message |
| Assessment editor | Side-by-side | Stacked steps | Stacked | Read-only notice |
| Matrix (CO/PO) | Full matrix | Scroll | Scroll | Read-only |
| Report | A4 preview | A4 preview | Fit width | Fit width |
| Review detail | Two panes | Two panes | Stacked | Stacked |

Marks entry is explicitly desktop/tablet-first per spec §6.

---

## 13. Page Count and Coverage

| Group | Pages | Count |
|---|---|---|
| Authentication | PG-01…PG-03 | 3 |
| Admin | PG-10…PG-26 | 17 |
| Faculty | PG-30…PG-52 | 23 |
| HOD | PG-60…PG-65 | 6 |
| Student (optional) | PG-70…PG-74 | 5 |
| Common | PG-80…PG-82 | 3 |
| **Total** | | **57** |

All pages listed in spec §5.1–5.15 are mapped:

| Spec screen | Page(s) |
|---|---|
| 5.1 Login/account | PG-01, PG-02, PG-03, PG-80 |
| 5.2 Faculty dashboard | PG-30 |
| 5.3 Course workspace | PG-32, PG-18 |
| 5.4 Student roster | PG-34, PG-16 |
| 5.5 Assessment builder | PG-35, PG-36, PG-37 |
| 5.6 Marks-entry grid | PG-39 |
| 5.7 CO mapping | PG-38, PG-46 |
| 5.8 Attendance | PG-40 |
| 5.9 Individual student report | PG-48 |
| 5.10 Course attainment dashboard | PG-44, PG-45 |
| 5.11 CES survey UI | PG-42, PG-43, PG-74 |
| 5.12 PO/PSO screen | PG-45, PG-46 |
| 5.13 Action plan screen | PG-50, PG-51 |
| 5.14 Configuration | PG-20 |
| 5.15 Reports/export center | PG-47, PG-49, PG-52 |

---

## 14. Open Questions

| ID | Question | Page impact |
|---|---|---|
| OQ-10 | Is Branch a real level? | PG-12 branch tab |
| OQ-11 | Is Student access in first release? | PG-70…PG-74 |
| OQ-14 | Which reports require HOD approval? | PG-49, PG-63 |
| OQ-19 | Do assignments contribute to CO attainment? | PG-36, PG-39, PG-44 |
| OQ-22 | Should HODs see individual student marks? | PG-61, PG-63, PG-64 |
| OQ-23 | Should the marks grid support autosave or explicit save only? | PG-39 |
| OQ-24 | Does the institution require per-session attendance? | PG-40 |

---

## 15. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial page catalogue and route map. |

