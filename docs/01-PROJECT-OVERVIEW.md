# 01 — Project Overview

> **Document ID:** DOC-01
> **Status:** Baseline v1.0 — 2026-12-06
> **Sources:** Official specification PDF (`docs/CIE_CO_Attainment_Platform_Specification.pdf`, §1–§3, §27, §30), repository `README.md`, reference register.
> **Related:** [02 Requirements](02-REQUIREMENTS.md) · [05 Workflow](05-USER-WORKFLOW.md) · [11 Calculation Logic](11-CALCULATION-LOGIC.md)

---

## 1. Project Identity

| Field | Value |
|---|---|
| **Project name** | CIE & CO Attainment Management Platform |
| **Repository** | `CIE-CO-Attainment-Management-Platform` |
| **Product type** | Web-based academic assessment, attainment, survey, and action-plan platform |
| **Primary users** | System administrators, course faculty, HOD/department reviewers, students (optional first release) |
| **Source workbook** | `1BCS302-OOPJ.xlsx` (referenced by the specification; **not present in the repository**) |
| **Documentation baseline** | v1.0, 2026-12-06 |
| **Implementation status** | Not started — documentation and scaffolding only |

### Terminology Note

| Term | Meaning in this project |
|---|---|
| **CIE** | Continuous Internal Evaluation. Used as institutional terminology; the specification does not expand the acronym. |
| **CO** | Course Outcome. |
| **PO** | Programme Outcome. |
| **PSO** | Programme Specific Outcome. |
| **CES** | Course End Survey. |
| **SEE** | Semester End Examination score used as the summative source in the inspected workbook. |
| **Attainment level** | An integer 0–3 derived from a percentage against thresholds 50/60/70. |
| **Direct attainment** | Attainment computed from marks/assessment evidence. |
| **Indirect attainment** | Attainment derived from the Course End Survey. |
| **Final CO attainment** | Weighted combination of direct and indirect CO attainment (currently 90/10). |

> The acronym expansions above are standard academic usage and are recorded for consistency. They do not change any rule in the specification.

---

## 2. Introduction

The platform digitizes the complete course-assessment lifecycle for an institution:

- Academic structure (departments, academic years, semesters, sections, courses)
- Users, roles, and course-level scopes
- Student rosters and enrolment
- Configurable assessments (CIE-I, CIE-II, CIE-III, assignments, formative, summative)
- Marks entry with Excel import/export
- Course Outcome (CO) mapping
- Attendance
- A deterministic calculation engine for CO, PO, and PSO attainment
- Course End Survey (CES) and indirect attainment
- Student and course reports
- Action plans with HOD review and approval
- Audit trail, notifications, and administration

It replaces a spreadsheet workflow modelled on `1BCS302-OOPJ.xlsx` with **one trusted data model and one trusted calculation engine**. Excel is retained only as an import/export format.

---

## 3. Problem Statement

The source workbook is a formula-heavy, manually maintained system with the following observed problems (spec §3):

| Problem | Observed evidence | Consequence |
|---|---|---|
| Duplicate manual entry | Separate sheets for CIE-I, CIE-II, CIE-III, IA, CES, attainment, PO/PSO, action plan | Faculty re-enter the same student and marks data across sheets; errors multiply. |
| High formula surface | **12,973 formula cells** across 8 worksheets (IA alone: 11,555) | Every structural change risks broken references. |
| Broken formulas | **106 `#REF!` cells** in `IA` (rows 202 and 205–209) | Results in affected rows are unreliable. |
| Inconsistent rosters | CIE-I: 186 USNs; CIE-II: 221; CIE-III: 200; CIE-III does not match the CIE-I/II cohort | Row-based links silently compare different cohorts. |
| Row-position coupling | Formulas assume fixed row/column layouts | Inserting a student can shift or break calculations. |
| No audit trail | Spreadsheet edits are not attributable or versioned | No traceability for marks, mappings, or approvals. |
| No access control | Anyone with the file can edit anything | Student data exposure and unauthorized changes. |
| Manual report assembly | Reports are assembled from sheet ranges | Slow, error-prone, and hard to reproduce. |
| Anomalous survey logic | CES Q6 excludes rating categories 0 and 1 while Q1–Q5 include all five | Indirect attainment may be inconsistent or non-comparable. |
| Undefined policy | Missing-mark, absence, CO count, and PO/PSO rules are not formally approved | Different faculty may compute different results. |

These are **documented findings from the specification**, not assumptions made by this documentation.

---

## 4. Proposed Solution

Replace spreadsheet calculation with a centralized, auditable web platform:

1. **Single source of truth** — one PostgreSQL data model for students, courses, assessments, marks, mappings, surveys, and results.
2. **Deterministic calculation service** — Java-based, `BigDecimal`, `ROUNDUP`-compatible, independently testable, versioned. It does not depend on Excel formula evaluation.
3. **Configuration over code** — thresholds, weights, CO counts, question structures, and mapping strengths are configurable with authorization, effective dates, and version history.
4. **Excel as a bridge** — Apache POI imports and exports; it never decides academic results.
5. **Traceability** — every calculation stores its inputs, configuration, policy version, output, timestamp, and a drill-down trace.
6. **Role-based, scoped access** — faculty see only assigned courses; HODs see only their department; students see only their own records.
7. **Reviewable outputs** — calculation snapshots, reports, and action plans are submitted to HOD review and approval.

---

## 5. Project Objectives

Derived from spec §2:

| ID | Objective |
|---|---|
| OBJ-01 | Eliminate duplicate manual entry across sheets. |
| OBJ-02 | Centralize student and course data. |
| OBJ-03 | Preserve workbook formula logic in a tested calculation service. |
| OBJ-04 | Support configurable assessments and CO mapping. |
| OBJ-05 | Generate individual and institutional reports. |
| OBJ-06 | Provide survey integration and action-plan drafting. |
| OBJ-07 | Maintain traceability for changes and report versions. |

---

## 6. Project Scope

### 6.1 In Scope (Spec §2)

| # | Module | Summary |
|---|---|---|
| 1 | Institution / department setup | Institution profile, departments, academic calendar |
| 2 | Users and roles | Accounts, RBAC, course/department scopes |
| 3 | Academic years, semesters, sections | Term structure for course offerings |
| 4 | Courses and COs | Course workspace, configurable COs |
| 5 | Student roster and import | USN-based roster, enrolment, bulk import |
| 6 | Assessments and question configuration | CIE templates, questions, choice groups, max marks |
| 7 | Marks entry | Spreadsheet-like grid, validation, attendance |
| 8 | Calculation engine | CIE totals, student CO, formative/summative, direct/indirect/final, PO/PSO |
| 9 | Course End Survey | Survey builder, responses, analytics, indirect attainment |
| 10 | CO attainment | Dashboards, targets, drill-down |
| 11 | PO/PSO mapping and reporting | CO-PO/PSO matrix, direct/indirect values, reports |
| 12 | Action plans | Gap detection, drafts, faculty edit, HOD review |
| 13 | Excel/PDF exports | Templates, reports, snapshots |
| 14 | Audit trail | Attributable changes with before/after values |
| 15 | Dashboards | Faculty and HOD overviews |
| 16 | Notifications | Alerts for missing data, reviews, jobs |

### 6.2 Out of Scope for First Release (Spec §2)

Unless explicitly added later:

- LMS integrations
- Online exam delivery or proctoring
- Payment systems
- Timetable generation
- Predictive ranking
- Automated grading of free-text answers
- Student mobile app

### 6.3 Scope Clarifications and Pending Items

| Item | Status | Note |
|---|---|---|
| Student portal access | `[OPTIONAL]` | Spec lists Student as "optional in phase 1". |
| Branch as an organizational level | `[PENDING]` | The specification names departments but not branches. The master project brief requests branch management. Do not model it as a confirmed rule until approved. |
| Multi-institution tenancy | `[PROPOSED]` | The data model includes `institution_id` for safety; full multi-tenant SaaS operations are not in scope. |
| AI-generated action-plan text | `[OPTIONAL]` | Draft-only; grounded in measured data; never auto-finalized. |
| Configurable CO count | `[CONFIRMED]` | Spec allows CO1–CO6 or a configurable count; the current course's 5-vs-6 count is `[PENDING]`. |

---

## 7. Target Users

| Role | Primary goals |
|---|---|
| **System Administrator** | Set up institution, departments, calendar, users, roles, templates, thresholds, and backups. |
| **Course Faculty** | Manage assigned courses, configure assessments, enter/import marks, run calculations, generate reports, draft action plans. |
| **HOD / Department Reviewer** | Monitor department completion, review and approve reports/action plans, request revisions. |
| **Student** (optional) | View own published marks/reports, submit surveys, view permitted feedback. |

Full role definitions and the permission matrix are in [03 — User Roles and Permissions](03-USER-ROLES-AND-PERMISSIONS.md).

---

## 8. Main Modules and Page Groups

| Page group | Representative pages | Primary roles |
|---|---|---|
| Authentication | Login, password reset, profile, forbidden | All |
| Admin | Institution, departments, calendar, users, courses, students, configuration, templates, audit, jobs | System Admin |
| Faculty | Dashboard, courses, roster, assessments, marks grid, CO mapping, attendance, imports | Course Faculty |
| Survey | Survey builder, publish, analytics | Faculty (build), Student (respond) |
| Attainment | CO dashboard, PO/PSO dashboard, CO-PO mapping | Faculty, HOD |
| Reports | Student report, course report, export center | Faculty, HOD |
| Action plans | Plan list, plan editor, review queue | Faculty, HOD |
| Common | Notifications, profile, error pages | All |

Detailed page specifications are in [04 — Page Structure](04-PAGE-STRUCTURE.md).

---

## 9. Technology Stack

The specification presents these as **recommended**, not formally approved. The repository scaffold mirrors the recommendation.

| Layer | Recommended technology | Status | Notes |
|---|---|---|---|
| Frontend | React + TypeScript | `[CONFIRMED — SPEC RECOMMENDED]` | SPA; library choices pending. |
| Frontend tooling | Vite, React Router, TanStack Query, React Hook Form, Zod | `[PROPOSED]` | Not named in the spec. |
| Backend | Java 21+ / Spring Boot REST API | `[CONFIRMED — SPEC RECOMMENDED]` | Version 3.x proposed. |
| Database | PostgreSQL | `[CONFIRMED — SPEC RECOMMENDED]` | Flyway migrations proposed. |
| Excel I/O | Apache POI | `[CONFIRMED — SPEC]` | File bridge only. |
| PDF | PDFBox or OpenPDF | `[CONFIRMED — SPEC, LICENCE REVIEW PENDING]` | Choose after licence review. |
| Async jobs | Background job queue / workers | `[CONFIRMED — SPEC]` | Technology pending; database-backed jobs acceptable initially. |
| File storage | Object storage | `[CONFIRMED — SPEC]` | Provider pending. |
| Auth | Institutional SSO if available, otherwise secure password + optional MFA | `[CONFIRMED — SPEC]` | Protocol and token strategy pending. |
| Hosting | Not specified | `[PENDING]` | Do not assume a provider. |

> **No ADR exists yet.** Treat the stack as the approved starting point only after the project owner records a decision in `docs/decisions/`.

---

## 10. High-Level Architecture

```mermaid
flowchart TB
    subgraph Client["Browser"]
        SPA["React + TypeScript SPA<br/>Role-based routes"]
    end

    subgraph API["Spring Boot API"]
        SEC["Security / RBAC"]
        CTRL["REST Controllers"]
        SVC["Application Services"]
        CALC["Calculation Engine<br/>deterministic · versioned · BigDecimal"]
        IMP["Excel Import/Export<br/>Apache POI"]
        JOB["Background Jobs"]
        AUD["Audit / Notifications"]
    end

    subgraph Data["Persistence"]
        PG[("PostgreSQL")]
        OBJ[("Object Storage<br/>uploads · exports")]
    end

    SPA -->|HTTPS / JSON| SEC
    SEC --> CTRL
    CTRL --> SVC
    SVC --> CALC
    SVC --> IMP
    SVC --> PG
    CALC --> PG
    IMP --> OBJ
    IMP --> PG
    JOB --> CALC
    JOB --> OBJ
    SVC --> AUD
    AUD --> PG
```

**Architectural principles:**

- Modular monolith organized by feature.
- Calculation engine has no web/Excel dependency.
- Excel is a bridge; PostgreSQL and the Java services are the system of record.
- Long-running imports, calculations, and exports are asynchronous and return job status.
- Report generation uses approved calculation snapshots, not live ad-hoc formulas.

Detailed architecture: [07 Frontend](07-FRONTEND-ARCHITECTURE.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [10 API](10-API-DOCUMENTATION.md).

---

## 11. Expected Outcomes

| Outcome | Measure |
|---|---|
| Single entry of marks | Faculty enter or import each mark once; all downstream results derive from it. |
| Deterministic results | Same inputs + same policy version → identical outputs, traceable. |
| Excel parity | Application outputs match an academic-approved reference dataset for all formula families. |
| Auditability | Every material change has actor, time, before/after, and reason where required. |
| Correct access | Faculty/HOD/student data scopes verified by authorization tests. |
| Reproducible reports | Reports carry course metadata, calculation version, timestamp, and snapshot values. |
| Controlled change | Threshold/weight changes are versioned, approved, and recalculated deliberately. |
| Reduced manual effort | End-to-end course completion without re-entering data in multiple sheets. |

---

## 12. Project Limitations and Constraints

| Constraint | Impact |
|---|---|
| Official workbook missing from the repository | Cell-level verification and approved parity datasets are blocked. Calculations documented from spec §11–17 must be re-verified. |
| Student roster inconsistency in the source workbook | The official cohort must be decided before pilot. Row-based links must not be migrated. |
| Broken `#REF!` formulas in `IA` | Affected rows must be identified and excluded or corrected before using the workbook as a benchmark. |
| CES Q6 anomaly | Indirect attainment cannot be finalized until the formula intent is approved. |
| CO count ambiguity (5 vs 6) | Attainment outputs must remain configurable; do not hard-code six. |
| PO/PSO policy ambiguity | Combined final grade and average-weight semantics require academic approval. |
| Missing-mark policy undefined | Denominators and eligibility rules are `[PENDING]`. |
| No approved design identity | UI tokens and components are proposals. |
| No confirmed hosting provider | Deployment guide is provider-neutral. |
| No formal stack ADR | Stack is recommended, not formally approved. |
| Student portal optional | Scope may change after approval. |

---

## 13. Documentation Map

| Doc | Purpose |
|---|---|
| [AGENTS.md](../AGENTS.md) | Agent operating rules and non-negotiables |
| [01](01-PROJECT-OVERVIEW.md) | This overview |
| [02](02-REQUIREMENTS.md) | Functional and non-functional requirements |
| [03](03-USER-ROLES-AND-PERMISSIONS.md) | Roles, scopes, permission matrix |
| [04](04-PAGE-STRUCTURE.md) | Every page, route, component, state |
| [05](05-USER-WORKFLOW.md) | End-to-end and role-wise workflows |
| [06](06-UI-UX-GUIDELINES.md) | Design system and accessibility |
| [07](07-FRONTEND-ARCHITECTURE.md) | Frontend structure and patterns |
| [08](08-BACKEND-ARCHITECTURE.md) | Backend modules and services |
| [09](09-DATABASE-SCHEMA.md) | Entities, keys, indexes, ER diagram |
| [10](10-API-DOCUMENTATION.md) | REST contracts and conventions |
| [11](11-CALCULATION-LOGIC.md) | Formula catalog, examples, pending decisions |
| [12](12-TESTING-STRATEGY.md) | Test strategy, cases, release gates |
| [13](13-IMPLEMENTATION-ROADMAP.md) | Phased delivery plan |
| [14](14-GIT-COLLABORATION.md) | Branching, commits, reviews |
| [15](15-DEPLOYMENT-GUIDE.md) | Environments, build, deploy, rollback |
| [16](16-TRACEABILITY-MATRIX.md) | Requirement-to-test traceability |
| [reference/README.md](../reference/README.md) | Reference status and missing-file register |

---

## 14. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial documentation baseline derived from the official specification. |
