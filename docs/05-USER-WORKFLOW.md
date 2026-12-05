# 05 — User Workflow

> **Document ID:** DOC-05
> **Status:** Baseline v1.0 — 2026-12-06
> **Sources:** Official specification §2, §5, §9, §18, §20, §25, §27; page catalogue `04`.
> **Related:** [02 Requirements](02-REQUIREMENTS.md) · [03 Roles](03-USER-ROLES-AND-PERMISSIONS.md) · [04 Pages](04-PAGE-STRUCTURE.md) · [11 Calculations](11-CALCULATION-LOGIC.md)

---

## 1. Purpose and Actors

This document describes how the platform is used end-to-end: from institution setup to HOD approval. It is the reference for page navigation, state transitions, prerequisites, and exception handling.

| Actor | Primary workflow responsibility |
|---|---|
| System Administrator | Structure, users, roles, courses, configuration, operations |
| Course Faculty | Course content, assessments, marks, survey, calculations, reports, action plans |
| HOD / Department Reviewer | Monitoring, review, approval/return |
| Student (optional) | View published results, submit survey |
| System | Validate, calculate, snapshot, audit, notify |

**Guiding rules**

1. Data flows **forward** from structure → roster → assessments → marks → calculations → reports → actions → review.
2. A later step is blocked until its prerequisites are complete **or** explicitly waived under policy.
3. Every material action is audited.
4. Recalculation never mutates history; it creates a new run.

---

## 2. End-to-End Academic Workflow

```mermaid
flowchart TD
    A["1. Admin creates institution"] --> B["2. Departments, branches*, years,<br/>semesters, sections"]
    B --> C["3. Users, roles, scopes"]
    C --> D["4. Courses"]
    D --> E["5. Assign faculty"]
    E --> F["6. Add/enroll students"]
    F --> G["7. Faculty views assigned courses"]
    G --> H["8. Create assessments"]
    H --> I["9. Questions, max marks,<br/>choice groups, CO mapping"]
    I --> J["10. Enter marks manually<br/>or import Excel"]
    J --> K["11. Validate marks"]
    K --> L["12. Save assessment data"]
    L --> M["13. Calculation engine runs"]
    M --> N["14. CO attainment<br/>(formative, summative, direct)"]
    N --> O["15. CES survey →<br/>indirect attainment"]
    O --> P["16. Final CO attainment"]
    P --> Q["17. PO/PSO attainment"]
    Q --> R["18. Reports"]
    R --> S["19. Action plans"]
    S --> T["20. HOD review:<br/>approve or return"]

    T -->|Return| S
    T -->|Approve| U["Approved & locked"]
    L -->|Marks change| M
    O -->|Survey change| P
    D -->|Config change| M

    style A fill:#eef2ff,stroke:#4f46e5
    style T fill:#fff7ed,stroke:#ea580c
    style U fill:#ecfdf5,stroke:#059669
```

\* Branch is optional and pending OQ-10.

---

## 3. Step-by-Step Specification

| # | Step | Actor | Page(s) | Input | System behaviour | Output / gate |
|---|---|---|---|---|---|---|
| 1 | Create institution | Admin | PG-11 | Name, code, timezone, branding | Validates uniqueness; seeds defaults only after approval | Institution profile exists |
| 2 | Create structure | Admin | PG-12, PG-13, PG-14 | Departments, (branches), years, semesters, sections | Validates codes, dates, hierarchy | Active academic term available |
| 3 | Create users and assign roles | Admin | PG-15 | User details, roles, scopes | Enforces unique identifier; last-admin guard; audits | Users can authenticate with correct scope |
| 4 | Create courses | Admin/Faculty | PG-17 | Code, title, department, year, semester, section | Validates offering uniqueness | Course exists in `DRAFT` |
| 5 | Assign faculty | Admin | PG-19 | Faculty user, role in course | Requires at least one primary before publish; audits | Faculty sees the course |
| 6 | Add/enroll students | Admin/Faculty | PG-16, PG-34, PG-41 | USN, name, department; enrol | USN normalization; duplicate block; transactional import | Enrolled roster |
| 7 | Faculty views assigned courses | Faculty | PG-30, PG-31, PG-32 | Login | Scope filter; dashboard completion | Course workspace accessible |
| 8 | Create assessments | Faculty | PG-35, PG-36 | Name, type, date, max marks, weight | Validates fields; applies template if chosen | Assessment in `DRAFT` |
| 9 | Configure questions, maxima, groups, CO mapping | Faculty | PG-36, PG-37, PG-38 | Questions/sub-questions, max marks, choice groups, COs | Validates labels/maxima/groups; coverage check | Structure ready for publish |
| 10 | Enter marks manually or import | Faculty | PG-39, PG-41 | Marks per question; Excel file | Grid validation; import preview; transactional save | Marks saved (or no change on failure) |
| 11 | Validate marks | System | PG-39 | Entered data | Numeric, range, status exclusivity, attendance, completeness | Valid state or row-level errors |
| 12 | Save assessment data | System | PG-39 | Validated data | Persists marks + audit; marks assessment `SUBMITTED`/locked per policy | Durable assessment data |
| 13 | Run calculation engine | Faculty/System | PG-44, PG-25 | Course, policy version, data | Deterministic calculation; trace; immutable run | `SUCCEEDED` run or failure |
| 14 | Calculate CO attainment | Engine | PG-44 | CO mappings, marks, targets, thresholds | Student CO → formative → summative → direct | CO results + levels |
| 15 | Calculate indirect attainment | Engine | PG-42, PG-43, PG-44 | Survey responses, CES rule, CO mapping | Response distribution → % → level → indirect CO | Indirect CO values |
| 16 | Calculate final CO | Engine | PG-44 | Direct + indirect + weights | `ROUNDUP(direct×0.90 + indirect×0.10, 2)` (current policy) | Final CO values + average |
| 17 | Calculate PO/PSO | Engine | PG-45, PG-46 | CO results, mapping strengths | Direct/indirect weighted sums, %, grade | PO/PSO results |
| 18 | Generate reports | Faculty | PG-47, PG-48, PG-49, PG-52 | Scope, format, options | Uses approved snapshot; metadata; formula-injection protection | Immutable report snapshot + file |
| 19 | Create action plans | Faculty | PG-50, PG-51 | Below-target outcomes, observations, actions | Gap detection; draft; faculty edit; required fields | Plan in `DRAFT`/`SUBMITTED` |
| 20 | Review and approve | HOD | PG-62, PG-63 | Submitted item, comment, decision | Approve or return; audit; notify faculty; lock on approval | `APPROVED` or `RETURNED` |

### 3.1 Prerequisite Matrix

| Action | Required prerequisites |
|---|---|
| Publish assessment | Questions with max marks; valid choice groups; CO mapping coverage (or approved waiver); at least one enrolled student |
| Enter marks | Published assessment; enrolled roster; unlocked state |
| Submit assessment | All required marks entered or status set; no validation errors |
| Calculate CO attainment | Locked/submitted marks; CO mappings; active policy; survey only for final step |
| Calculate final CO | Direct CO results + indirect CO results |
| Calculate PO/PSO | Final CO results + CO–PO/PSO mapping |
| Generate attainment report | Immutable calculation run; report permission |
| Submit action plan | At least one below-target outcome or flagged concern; observation/action/owner/due date |
| HOD approval | Item submitted; reviewer is not the author; calculation version present |

---

## 4. Role-Wise Workflows

### 4.1 System Administrator — Setup Sequence

```mermaid
sequenceDiagram
    actor A as Admin
    participant P as Platform
    A->>P: Create institution profile
    A->>P: Create departments (+ branches if approved)
    A->>P: Create academic year and semesters
    A->>P: Create sections
    A->>P: Create users and assign roles/scopes
    A->>P: Create courses for the active term
    A->>P: Assign faculty (primary + co-faculty)
    A->>P: Configure policy (thresholds, weights, targets)
    P-->>A: Setup completeness checklist
    A->>P: Verify jobs, templates, audit
```

**Exit criteria:** an admin can see a complete term with at least one course, one faculty, and an enrolled roster.

### 4.2 Course Faculty — Course Cycle

```mermaid
sequenceDiagram
    actor F as Faculty
    participant P as Platform
    participant E as Calculation Engine
    F->>P: Open assigned course
    F->>P: Define/confirm COs
    F->>P: Import/enroll roster
    F->>P: Create assessments from template
    F->>P: Configure questions, maxima, choice groups
    F->>P: Map questions to COs
    P-->>F: Coverage + validation summary
    F->>P: Enter or import marks
    P-->>F: Row-level validation
    F->>P: Submit/lock marks
    F->>E: Run calculation
    E-->>P: CO direct results + trace
    F->>P: Build/publish CES
    P-->>F: Response analytics
    F->>E: Recalculate for indirect/final
    E-->>P: Final CO + PO/PSO
    F->>P: Generate reports
    F->>P: Draft/submit action plan
```

### 4.3 HOD — Review Cycle

```mermaid
sequenceDiagram
    actor H as HOD
    participant P as Platform
    participant F as Faculty
    H->>P: Open department completion
    P-->>H: Courses with missing/incomplete items
    H->>P: Open review queue
    H->>P: Inspect report/action plan + calc version
    alt Approve
        H->>P: Approve with optional comment
        P-->>F: Notification: approved
        P-->>P: Lock approved item
    else Return
        H->>P: Return with required comment
        P-->>F: Notification: revision requested
        F->>P: Revise and resubmit
    end
```

### 4.4 Student — Survey and Results (Optional)

```mermaid
sequenceDiagram
    actor S as Student
    participant P as Platform
    S->>P: Log in (if enabled)
    P-->>S: Published courses/results only
    S->>P: Open course-end survey
    S->>P: Submit ratings (0–4)
    P-->>S: Confirmation (no identity stored if anonymous)
    S->>P: View own published report
```

> Student access is `[OPTIONAL]` pending OQ-11.

---

## 5. State Machines

### 5.1 Assessment Lifecycle

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> PUBLISHED: publish (validated)
    PUBLISHED --> LOCKED: lock / submit
    LOCKED --> PUBLISHED: unlock (authorized + reason)
    LOCKED --> CALCULATED: calculation succeeded
    CALCULATED --> SUBMITTED: submitted for review
    SUBMITTED --> APPROVED: HOD approves
    SUBMITTED --> RETURNED: HOD returns
    RETURNED --> DRAFT: revise
    APPROVED --> [*]
    DRAFT --> ARCHIVED: discard
```

**Rules**

- Editing is allowed only in `DRAFT` and `RETURNED` (with revision).
- `LOCKED` is read-only except through an audited unlock.
- `CALCULATED` is a projection of run status; a later marks change marks results `STALE`.
- `APPROVED` is immutable; changes require a new revision.

### 5.2 Calculation Run

```mermaid
stateDiagram-v2
    [*] --> QUEUED
    QUEUED --> RUNNING
    RUNNING --> SUCCEEDED
    RUNNING --> FAILED
    SUCCEEDED --> SUPERSEDED: newer approved run
    FAILED --> QUEUED: retry (new run)
    SUCCEEDED --> STALE: inputs/policy changed
    STALE --> QUEUED: recalculate
```

A run is **immutable**. Recalculation creates a new run; the prior successful run remains available and is marked `SUPERSEDED`/`STALE`, never edited.

### 5.3 Action Plan Lifecycle

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> SUBMITTED: faculty submits
    SUBMITTED --> UNDER_REVIEW: HOD opens
    UNDER_REVIEW --> APPROVED: approve
    UNDER_REVIEW --> RETURNED: return with comment
    RETURNED --> DRAFT: revise
    APPROVED --> CLOSED: cycle closed / outcomes recorded
    CLOSED --> [*]
```

### 5.4 Report Snapshot

```mermaid
stateDiagram-v2
    [*] --> REQUESTED
    REQUESTED --> GENERATING
    GENERATING --> GENERATED
    GENERATING --> FAILED
    GENERATED --> ARCHIVED
    FAILED --> REQUESTED: retry
```

---

## 6. Alternative Workflows

### 6.1 Marks via Excel Instead of Manual Entry

1. Faculty exports the marks template for the assessment.
2. Faculty fills it offline.
3. Faculty uploads it in PG-41.
4. System maps columns, validates USNs and maxima, shows preview.
5. Faculty confirms; import is transactional.
6. System records source metadata and audit.
7. Faculty submits/locks and runs calculation.

**Difference from manual:** entry source is `IMPORT`; errors are batch-oriented; user must confirm preview.

### 6.2 Best-of Tie

If two option bundles tie, `MAX` selects the same value; the total is unchanged. The report should show both bundle sums and indicate the selected value without inventing a tie-break rule. No tie-break preference is documented.

### 6.3 Absent / Withheld / Exempt Student

1. Faculty sets the student's per-question or per-assessment status instead of a numeric mark.
2. System validates exclusivity (no numeric mark plus status).
3. Denominator effect follows the approved missing-mark policy (OQ-08).
4. Reports show the status, not a zero, unless policy explicitly treats it as zero.

> **Do not implement** a denominator choice before OQ-08 is approved.

### 6.4 Roster Change After Marks Exist

1. Faculty adds/removes a student.
2. System audits the change and flags affected calculations `STALE`.
3. If a student is removed, historical marks are retained with an unenrolled status (no silent deletion).
4. Faculty recalculates; a new run is created.

### 6.5 Faculty Reassignment

1. Admin adds the new faculty and removes the old assignment.
2. Old faculty loses write access immediately; new faculty gains access.
3. Existing submissions remain attributed to the original author.
4. Audit records both assignments.

### 6.6 Policy/Threshold Change

1. Admin creates a new policy version (draft).
2. System validates weights/thresholds and previews affected courses.
3. Authorized approver activates the version with an effective date.
4. Affected results are marked `STALE`.
5. Recalculation runs create new results; prior snapshots remain reproducible.

### 6.7 HOD Return Loop

1. HOD returns with a mandatory comment.
2. Faculty receives notification and reopens the item.
3. Faculty revises and resubmits.
4. HOD reviews the new version; prior version remains in history.

### 6.8 Survey Collection

1. Faculty publishes a survey with an open/close window.
2. Students (or an approved collection method) submit once.
3. Anonymous mode stores no identity link; duplicate control uses a non-identifying token.
4. Analytics show counts and percentages; indirect attainment is computed only after the approved rule (OQ-04/OQ-06).
5. Survey changes after calculation mark results `STALE`.

### 6.9 Late or Partial Survey Responses

Partial responses are counted only if the approved rule defines eligibility. Until then, the platform must not silently drop or impute responses. Show response count and rate; block final attainment if the policy requires a minimum response rate (if such a rule is approved).

---

## 7. Error and Exception Scenarios

| # | Scenario | Detection | System behaviour | User guidance |
|---|---|---|---|---|
| E-01 | Duplicate USN in roster import | Import validation | Block commit; list duplicates | Fix source rows and re-upload |
| E-02 | Unknown student in marks import | Match by USN | Block commit; list unknown USNs | Enroll student or correct USN |
| E-03 | Roster mismatch across CIE sheets | Reconciliation | Warn; block legacy import until resolved | Decide official cohort (OQ-01) |
| E-04 | Mark exceeds question max | Cell/row validation | Reject cell; show max | Correct value |
| E-05 | Negative or non-numeric mark | Validation | Reject; retain previous value | Enter numeric ≥ 0 |
| E-06 | Missing question→CO mapping | Publish/mapping validation | Block publish or require approved waiver | Map questions |
| E-07 | Zero denominator (no eligible students) | Calculation guard | Return safe empty/N/A; no divide-by-zero | Verify roster/eligibility |
| E-08 | Attended > conducted | Attendance validation | Reject inline and on save | Correct counts |
| E-09 | Survey has no responses | Analytics guard | Show empty state; no indirect result | Extend window or close |
| E-10 | Q6 rule unapproved | Policy check | Block final indirect attainment | Obtain academic decision |
| E-11 | PO max weight = 0 | Calculation guard | Return empty/0 with explanation | Add mappings |
| E-12 | Missing CO result for PO | Dependency check | Block PO run with missing list | Run CO calculation |
| E-13 | Weights do not total 100 | Config validation | Block activation | Correct weights |
| E-14 | Thresholds unordered | Config validation | Block activation | Order thresholds |
| E-15 | Concurrent marks edit | Optimistic lock | Return `409` with current values | Reload/merge |
| E-16 | Edit locked assessment | State check | `403/409` with reason | Request authorized unlock |
| E-17 | Import fails mid-run | Transaction | Roll back all rows; job `FAILED` | Fix and retry with same idempotency key |
| E-18 | Calculation job fails | Job status | Prior successful run intact; error trace | Retry or contact support |
| E-19 | Faculty removed mid-workflow | Authorization check | Block next request; preserve draft | Reassign |
| E-20 | HOD approves own item | Separation-of-duties check | Block approval | Assign another reviewer |
| E-21 | Stale report after recalculation | Version comparison | Show "results updated" warning | Regenerate report |
| E-22 | Duplicate survey response | Response token check | Reject/replace per policy | Show already-submitted state |
| E-23 | Anonymous identity leak risk | Design/security test | Block storing identity | Configure anonymous mode correctly |
| E-24 | `#REF!` equivalent / broken legacy formula | Import audit | Reject formula-only cells without cached values | Provide clean data |
| E-25 | Uploaded file has macros/unsupported layout | File validation | Reject with reason | Use official template |
| E-26 | Export contains formula-like text | Export sanitizer | Neutralize leading `=+-@` | No action needed |
| E-27 | User accesses unassigned course | Authorization | `403`, logged | Request assignment |
| E-28 | Session expires mid-entry | Auth check | Preserve unsaved draft locally; redirect with return path | Re-login and resume |

---

## 8. Page Navigation Flows

### 8.1 Admin Setup

```mermaid
flowchart LR
    A["PG-10 Admin"] --> I["PG-11 Institution"]
    A --> D["PG-12 Departments"]
    A --> C["PG-13 Calendar"]
    A --> S["PG-14 Sections"]
    A --> U["PG-15 Users"]
    A --> CO["PG-17 Courses"]
    CO --> F["PG-19 Faculty"]
    CO --> ST["PG-16 Students"]
    A --> CFG["PG-20 Configuration"]
    A --> J["PG-25 Jobs"]
    A --> AU["PG-24 Audit"]
```

### 8.2 Faculty Course Completion

```mermaid
flowchart TD
    CW["PG-32 Course Workspace"] --> CO["PG-33 Outcomes"]
    CW --> RO["PG-34 Roster"]
    RO --> IM["PG-41 Import"]
    CW --> AS["PG-35 Assessments"]
    AS --> ED["PG-36 Editor"]
    ED --> QG["PG-37 Questions/Groups"]
    QG --> CM["PG-38 CO Mapping"]
    CM --> MK["PG-39 Marks"]
    MK --> CALC["PG-44 CO Attainment"]
    CW --> SV["PG-42 Survey"]
    SV --> SA["PG-43 Analytics"]
    CALC --> POM["PG-46 PO Mapping"]
    POM --> PO["PG-45 PO/PSO"]
    CALC --> REP["PG-47..PG-49 Reports"]
    CALC --> AP["PG-50/51 Action Plan"]
    AP --> REVIEW["Submit to PG-62"]
```

### 8.3 HOD Review

```mermaid
flowchart LR
    H["PG-60 HOD"] --> C["PG-61 Courses"]
    H --> Q["PG-62 Queue"]
    Q --> D["PG-63 Detail"]
    D -->|Approve| OK["Approved"]
    D -->|Return| RV["Returned"]
    H --> AT["PG-64 Attainment"]
    H --> CM["PG-65 Completion"]
```

---

## 9. Recalculation Triggers

From spec §20. Any of these marks affected results `STALE` and queues/permits recalculation:

| Trigger | Affected results |
|---|---|
| Mark edited | Assessment total, student CO, formative/summative/direct/final, PO/PSO |
| Question max marks changed | Assessment total, CO denominators |
| Question/CO mapping changed | Student CO, formative/direct/final, PO/PSO |
| Assessment structure changed | Totals, mappings, results |
| Enrolment changed | Denominators, formative %, summative %, attainment |
| Survey response changed | Indirect CO, final CO, PO/PSO indirect |
| Threshold/target changed | Levels, attainment, action-plan gaps |
| Weight changed | Direct/final CO, PO/PSO |
| Policy version activated | All results using the policy |
| Report template changed | Future reports only (not historical snapshots) |

**Rule:** recalculation is explicit/queued, versioned, and never silently overwrites an approved run.

---

## 10. RACI Summary

| Activity | Admin | Faculty | HOD | Student | System |
|---|---|---|---|---|---|
| Institution/structure | A/R | I | I | — | C |
| Users/roles | A/R | I | I | — | C |
| Courses | A/R | R | I | — | C |
| Faculty assignment | A/R | I | I | — | C |
| Roster/enrolment | C | A/R | I | — | C |
| Assessments/mapping | I | A/R | C | — | C |
| Marks entry | I | A/R | I | — | C |
| Calculation | C | R | I | — | A/R |
| Survey | I | A/R | I | R | C |
| Reports | I | A/R | C | I | C |
| Action plans | I | A/R | A | — | C |
| Approval | I | C | A/R | — | C |
| Audit | A/R | I | R | — | C |

`A` = accountable · `R` = responsible · `C` = consulted · `I` = informed.

---

## 11. Workflow Acceptance Criteria

- [ ] A faculty member can complete an entire course without re-entering data in a second sheet/screen.
- [ ] Every forward step is blocked with actionable errors when prerequisites are missing.
- [ ] Every state transition is authorized, validated, and audited.
- [ ] Recalculation never mutates a prior run or snapshot.
- [ ] HOD cannot approve an item they authored.
- [ ] Roster/marks imports are transactional.
- [ ] Stale results are visibly flagged after input or policy changes.
- [ ] Reports and action plans carry the calculation/policy version.

---

## 12. Open Questions Affecting Workflow

| ID | Question | Workflow impact |
|---|---|---|
| OQ-01 | Official roster cohort | Steps 6, 10, 13 blocked for legacy migration |
| OQ-04 | CES Q6 rule | Step 15/16 |
| OQ-06 | CES→CO mapping | Step 15 |
| OQ-08 | Missing-mark policy | Steps 11, 14 |
| OQ-13 | Summative per CO or course-level | Step 14 |
| OQ-14 | Report approval policy | Steps 18, 20 |
| OQ-19 | Assignments' role | Steps 9, 14 |
| OQ-20 | Direct/indirect weights for PO/PSO | Step 17 |
| OQ-23 | Autosave vs explicit save | Step 10 |
| OQ-25 | Minimum survey response rate | Steps 15, 16 |

---

## 13. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial end-to-end and role workflows. |
