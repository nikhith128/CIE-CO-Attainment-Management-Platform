# AGENTS.md — Operating Instructions for AI Coding Agents

> **Project:** CIE & CO Attainment Management Platform
> **Repository:** `CIE-CO-Attainment-Management-Platform`
> **Documentation baseline:** v1.0 — 2026-12-06
> **Current milestone:** Documentation and architecture planning only.
> **Do not build the frontend or backend, and do not modify application source code, until the project owner explicitly approves the implementation roadmap.**

---

## 1. Project Overview

This platform replaces the manual Excel workflow used for Continuous Internal Evaluation (CIE) marks, Course Outcome (CO) attainment, Programme Outcome (PO) / Programme Specific Outcome (PSO) attainment, Course End Survey (CES), and action plans.

The authoritative source of truth is:

1. `docs/CIE_CO_Attainment_Platform_Specification.pdf` — the official requirements blueprint.
2. `reference/official-cie-workbook.xlsx` — the official workbook (`1BCS302-OOPJ.xlsx`). **This file is currently missing.**
3. This documentation set, which translates the sources into implementable rules.

The platform must preserve the academic computation rules of the workbook while replacing spreadsheet calculation with a deterministic, versioned, server-side calculation engine. Excel is an import/export format, **never the live calculation engine**.

Repository contains empty feature/package scaffolds only. No build files and no application source code exist yet; only the initial scaffold commits are present.

---

## 2. Read the Documentation Before Implementing

Read the documents relevant to your task **before** writing code. Read `01`, `02`, and this file for every task.

| If your task involves… | Read first |
|---|---|
| Project goals, scope, stack, constraints | `docs/01-PROJECT-OVERVIEW.md` |
| Any feature, rule, or acceptance criterion | `docs/02-REQUIREMENTS.md` |
| Roles, permissions, data scoping | `docs/03-USER-ROLES-AND-PERMISSIONS.md` |
| Screens, routes, forms, tables, states | `docs/04-PAGE-STRUCTURE.md` |
| End-to-end academic process | `docs/05-USER-WORKFLOW.md` |
| Visual design, components, accessibility | `docs/06-UI-UX-GUIDELINES.md` |
| Frontend structure, routing, state | `docs/07-FRONTEND-ARCHITECTURE.md` |
| Backend modules, services, jobs, security | `docs/08-BACKEND-ARCHITECTURE.md` |
| Tables, columns, keys, indexes | `docs/09-DATABASE-SCHEMA.md` |
| API contracts and error formats | `docs/10-API-DOCUMENTATION.md` |
| **Any CIE/CO/PO/PSO/CES calculation** | `docs/11-CALCULATION-LOGIC.md` — **mandatory** |
| Test cases, parity, release gates | `docs/12-TESTING-STRATEGY.md` |
| Phase order, dependencies, deliverables | `docs/13-IMPLEMENTATION-ROADMAP.md` |
| Branching, commits, reviews | `docs/14-GIT-COLLABORATION.md` |
| Environments, build, deploy, rollback | `docs/15-DEPLOYMENT-GUIDE.md` |
| Requirement → module → page → API → DB → test | `docs/16-TRACEABILITY-MATRIX.md` |

If a document is silent on a requirement, **stop and record an open question** in `docs/decisions/`. Do not fill the gap with an assumption.

---

## 3. Source-of-Truth Hierarchy and Conflict Protocol

When sources disagree, apply this order:

1. **Approved decision records** in `docs/decisions/` (none recorded yet).
2. **Official specification PDF** — requirements, formula catalog, constraints.
3. **Official workbook** — cell-level formula behaviour, once supplied and sanitized.
4. **This documentation set** — derived implementation guidance.
5. **Existing code** — implementation reality, but never a justification to violate 1–4.

**Conflict protocol:**

1. Stop work on the affected feature.
2. Capture both versions of the rule with source references.
3. Add an entry under the relevant "Open Questions" section of `docs/02-REQUIREMENTS.md` and `docs/11-CALCULATION-LOGIC.md`.
4. Create a decision record in `docs/decisions/` (template in `docs/11` Appendix D).
5. Resume only after the decision is marked **APPROVED**.

Never "fix" a conflict by choosing the easier implementation.

---

## 4. Status Labels

Use these labels consistently in code comments, PRs, and documentation changes:

| Label | Meaning |
|---|---|
| `[CONFIRMED]` | Stated in the official specification or an approved decision. Implement exactly. |
| `[PROPOSED]` | A recommendation from this documentation set. Requires approval; do not treat as final. |
| `[PENDING]` | Blocked on an academic/technical decision. Do not hard-code a guess. |
| `[OPTIONAL]` | Enhancement outside the first release; build only if explicitly scheduled. |

---

## 5. Non-Negotiable Rules

1. **Do not invent academic rules, formulas, thresholds, permissions, or business requirements.** If it is not in the spec, workbook, or an approved decision, it is a `[PENDING]` question.
2. **Do not use Apache POI `FormulaEvaluator` as the authoritative calculation engine.** Calculations run in the Java calculation service.
3. **Match records by UUID / USN, never by spreadsheet row position or student name.**
4. **Enforce authorization on the server for every resource request.** Client-side route guards are UX only.
5. **Calculations must be deterministic and versioned** using `BigDecimal`, with explicit scale and `ROUNDUP` semantics.
6. **Persist the calculation inputs, configuration, policy version, output, timestamp, and report snapshot.**
7. **Imports are transactional.** A failed import rolls back completely. Large jobs are asynchronous and idempotent.
8. **Audit every mutation** of marks, mappings, configuration, approvals, locks/unlocks, imports, exports, and report generation.
9. **Distinguish `NOT_ENTERED`, `ABSENT`, `WITHHELD`, `EXEMPT`, and `ZERO`.** Never silently coerce missing data to zero. The denominator impact is `[PENDING]` approval.
10. **Never commit secrets, `.env` files, or student personal data.** Use environment variables and sanitized test fixtures.
11. **Never change thresholds, weights, formulas, or permissions silently.** Changes require a versioned configuration record and, where specified, approval.
12. **Update the documentation when behaviour changes.** A PR that changes behaviour without updating the relevant doc is incomplete.

---

## 6. Architecture Rules

### 6.1 Overall

- **Style:** modular monolith, package-by-feature. Do not introduce microservices without an approved ADR.
- **Frontend:** React + TypeScript single-page application. [RECOMMENDED IN SPEC]
- **Backend:** Java 21+ / Spring Boot REST API. [RECOMMENDED IN SPEC]
- **Database:** PostgreSQL with Flyway migrations. [RECOMMENDED IN SPEC / TOOLING PROPOSED]
- **Excel:** Apache POI as a file bridge only.
- **PDF:** PDFBox or OpenPDF, subject to licence review.
- **Async work:** background jobs for large imports, calculations, and report exports; return job IDs and status.
- **Storage:** object storage for uploaded source files and generated exports; never store binary blobs in the primary database.
- **Calendars/time:** store UTC (`timestamptz`), render in institution timezone.

### 6.2 Dependency Direction

```text
Controller → Application Service → Domain (calculation/policy) → Repository → PostgreSQL
                     ↓
              Job / Event / Audit
```

- Controllers never contain business logic.
- Repositories never contain calculation logic.
- The calculation module has no dependency on web, Excel, or UI modules.
- Reporting reads approved calculation outputs and snapshots; it does not recalculate independently.

### 6.3 Layer Boundaries

| Layer | May depend on | Must not depend on |
|---|---|---|
| `auth` | `common`, `audit` | `marks`, `calculation`, `reporting` |
| `assessment`, `marks` | `course`, `student`, `common`, `audit` | `reporting`, `survey` |
| `calculation` | `course`, `marks`, `survey` (read), `configuration` | web, POI, reporting |
| `reporting` | `calculation` (read), `storage` | `marks` write paths |
| `excel` | `assessment`, `marks`, `student`, `course` | `reporting` internals |

---

## 7. Coding Standards

### 7.1 Java (Backend)

- Java 21 language level; Spring Boot 3.x conventions. [VERSION PROPOSED]
- Constructor injection only. No field injection.
- Use records for immutable request/response DTOs and calculation inputs.
- Domain services are stateless and deterministic where they compute results.
- Use `BigDecimal` for all marks, percentages, weights, and attainment values. Never `double`/`float`.
- Rounding mode is **`RoundingMode.UP`** to reproduce Excel `ROUNDUP` (away from zero). Do not substitute `HALF_UP`.
- Explicit scales: marks `scale 2`, percentages `scale 2` after rounding, intermediate arithmetic may use higher scale and must be documented.
- Validate at the boundary (Bean Validation) **and** in the domain (invariants).
- Throw typed domain exceptions; map to API error codes in one place.
- No `System.out`; use structured logging.
- No secrets or student PII in logs.
- Prefer immutable objects and pure functions in the calculation package.
- Unit tests are mandatory for every calculation branch and boundary.

### 7.2 TypeScript (Frontend)

- `strict: true`; no `any` unless justified and lint-suppressed deliberately.
- Functional components and hooks only.
- Feature-first folders: `src/features/<feature>/`.
- Server state via a query library; do not copy server data into a global store.
- Validate forms with a schema library; share types where practical.
- **No authoritative calculation in the frontend.** Display values returned by the backend; previews must be labelled as previews.
- Every async view implements loading, empty, error, and success states.
- Accessibility is part of definition of done, not a later task.

### 7.3 SQL / Database

- Schema changes only through versioned migrations. No manual production DDL.
- `snake_case` identifiers; plural table names.
- UUID primary keys; `timestamptz` timestamps; `numeric` for exact values.
- Foreign keys and uniqueness constraints are mandatory for relational integrity.
- Index every foreign key and every high-cardinality filter column used by list screens.
- Soft delete only where explicitly documented; otherwise restrict deletion.
- Store JSON only for genuinely schemaless payloads (calculation trace, snapshot, import preview), never to avoid modelling core entities.

---

## 8. API Conventions

- Base path: `/api` as used in the specification. URL versioning (`/api/v1`) is a `[PROPOSED]` enhancement pending an ADR; do not mix both styles.
- JSON request/response bodies; UTF-8.
- Authentication required on every endpoint except login, password reset, and health.
- Authorization checked server-side on every resource.
- Consistent error envelope: `timestamp`, `status`, `code`, `message`, `details[]`, `correlationId`, `path`.
- Validation failures return `400` with field-level details; business-rule conflicts return `409` or `422` as documented.
- Pagination: `page` (0-based), `size`, `sort`; response includes `totalElements`, `totalPages`.
- Filtering and sorting are explicit query parameters, never raw SQL fragments.
- Uploads use `multipart/form-data` with type/size validation and a preview step.
- Imports accept an `Idempotency-Key`; repeating the same key returns the original result.
- Every request carries/propagates a correlation ID for tracing.
- No student PII in URLs or query strings.
- Mark every proposed endpoint as `[PROPOSED]` until confirmed in `docs/api/openapi.yaml`.

See `docs/10-API-DOCUMENTATION.md` for the full contract.

---

## 9. Authentication and Authorization Rules

- **RBAC + scope.** Roles: `SYSTEM_ADMIN`, `HOD_REVIEWER`, `COURSE_FACULTY`, `STUDENT` (optional phase 1).
- Scopes: institution, department, course, self.
- Deny by default. Every endpoint declares required permission and scope.
- Faculty may access only assigned courses and their students' data for those courses.
- HOD may access only their authorized department(s).
- Students may access only their own published records and their own survey submissions.
- Admin configuration is separate from course-level settings.
- Password storage must use a modern adaptive hash (Argon2id or bcrypt). [ALGORITHM PENDING]
- Session/token expiry, logout, and optional MFA are required. Institutional SSO is preferred when available.
- Locked/published records are read-only except through an audited unlock action by an authorized role.
- Never trust a role or course ID supplied by the client without server-side ownership checks.

See `docs/03-USER-ROLES-AND-PERMISSIONS.md`.

---

## 10. UI/UX Standards

- Follow `docs/06-UI-UX-GUIDELINES.md` and the page specs in `docs/04-PAGE-STRUCTURE.md`.
- Interface must be clean, professional, and usable by college faculty on laptop/tablet.
- Marks entry is desktop/tablet-first: sticky identifier columns, keyboard navigation, bulk paste, clear dirty/saved states, row-level validation.
- No silent overwrites. Confirm destructive, publish, lock, unlock, and configuration actions.
- Always show calculation timestamp and calculation/policy version on result screens and reports.
- Every screen implements empty, loading, error, and success states.
- Status is conveyed by text + icon + colour, never colour alone.
- Meet WCAG 2.1 AA: contrast, focus visibility, labels, keyboard access, screen-reader feedback.
- No final visual identity has been approved; design tokens in `06` are proposals.

---

## 11. Calculation Engine Rules

Read `docs/11-CALCULATION-LOGIC.md` before touching any calculation.

- Implement the documented formulas exactly. Do not "simplify" algebra or replace `ROUNDUP`.
- Threshold comparisons are explicit: `< 50 → 0`, `>= 50 and < 60 → 1`, `>= 60 and < 70 → 2`, `>= 70 → 3`.
- Formative and summative **levels** (0–3) feed direct attainment, not raw percentages, unless an approved policy says otherwise.
- Missing/absent/withheld/exempt handling is `[PENDING]`. Do not choose a denominator policy unilaterally.
- Every result must carry a calculation trace: inputs, denominator, threshold, count, result, policy version.
- Every calculation run is immutable. Recalculation creates a new run; it never mutates history.
- Configuration changes create a new policy version, preview impact, require authorization, and trigger recalculation of affected courses.
- The calculation module must be independently testable without a database or web layer.

---

## 12. Data and Excel Rules

- Apache POI reads/writes files; it does not decide academic results.
- Every import follows: upload → identify sheet → preview mapping → validate → confirm → transactional import → job → summary.
- Normalize USNs; reject duplicates and unknown students.
- Validate marks: numeric, non-negative, not exceeding question maximum.
- Validate mappings: every question mapped (or explicitly flagged), CO exists, marks coverage complete.
- Reject macros, unsupported layouts, and formula-only cells without usable cached values.
- Protect against CSV/XLSX formula injection on export (prefix dangerous leading characters).
- Retain source-file metadata (name, checksum, uploader, timestamp) for traceability.
- Do not trust sheet dimensions as record counts.
- Never log full student rows.

---

## 13. Testing Requirements

- Test pyramid: unit → integration → API → E2E.
- Calculation parity against an academic-approved reference dataset is a release blocker.
- Boundary tests are mandatory: `49.99`, `50`, `59.99`, `60`, `69.99`, `70`, target `59.99`/`60`, empty marks, zero maximum, absent/withheld, all students, no students.
- Authorization tests for every role and every scope violation (IDOR).
- Import tests: duplicate USN, unknown student, negative marks, over-max marks, missing mapping, bad workbook, rollback.
- Report tests: content correctness, calculation version, no stale data, formula-injection safety.
- E2E: faculty completes a course end-to-end without re-entering data in multiple sheets.
- No merge without tests for new behaviour; no disabling failing tests to pass a build.

See `docs/12-TESTING-STRATEGY.md`.

---

## 14. Security Requirements

- TLS in transit; encryption at rest for database and object storage.
- Least privilege; server-side authorization; no public exposure of student records.
- Validate and scan uploads; limit type and size; store outside the web root with access-controlled links.
- Rate-limit authentication and expensive endpoints.
- Structured audit logs with actor, action, entity, before/after, timestamp, correlation ID.
- No PII in application logs; mask identifiers where possible.
- Secrets only via environment/secret manager; rotate compromised credentials.
- Backups encrypted and restore-tested.
- Dependency and container scanning in CI.
- Follow OWASP ASVS/Top 10 guidance for the implemented surface.

---

## 15. Error-Handling Standards

- One global exception handler per API surface; no stack traces to clients.
- Stable machine-readable error codes (e.g., `MARKS_EXCEEDS_MAX`, `ROSTER_DUPLICATE_USN`).
- User-safe messages; details for field-level validation.
- Correlation ID returned to the user and logged.
- Failed imports/calculations leave no partial state and are reported with actionable reasons.
- Frontend: inline field errors, page-level error state with retry, and toast for transient results.
- Never swallow exceptions silently.

---

## 16. Git Collaboration Rules

- Protected `main`; no direct commits to `main`.
- Branch naming: `feature/<phase>-<slug>`, `fix/<slug>`, `docs/<slug>`, `chore/<slug>`.
- Conventional Commits: `feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`.
- Pull request required; at least one reviewer; CI must pass.
- Squash merge; delete branch after merge.
- No force-push to shared branches; resolve conflicts locally and re-run tests.
- Never commit secrets, `.env`, generated build output, or student data.
- Reference requirement IDs and phase in PR descriptions.

See `docs/14-GIT-COLLABORATION.md`.

---

## 17. Development Workflow and Phase Gates

For every task:

1. **Read** the relevant docs and the current phase in `docs/13-IMPLEMENTATION-ROADMAP.md`.
2. **Confirm scope and decisions.** If a `[PENDING]` rule blocks you, stop and ask.
3. **Plan** the smallest vertical slice (API + DB + UI + tests).
4. **Implement** behind the documented contracts.
5. **Test** unit, integration, authorization, and boundary cases.
6. **Verify** acceptance criteria from `docs/02-REQUIREMENTS.md`.
7. **Update documentation** and the decision log.
8. **Report** what changed, what was verified, and what remains open.

Do not begin a later phase until the current phase's completion criteria and exit gate in `docs/13` are met.

---

## 18. Definition of Done

A task is done only when:

- [ ] Behaviour matches the requirement ID and acceptance criteria.
- [ ] Server-side authorization and scope checks are implemented and tested.
- [ ] Validation covers boundary and failure cases.
- [ ] Unit and integration tests pass; no skipped/failing tests.
- [ ] Calculation changes have parity/boundary tests with an approved dataset.
- [ ] Audit logging is present for mutations.
- [ ] UI covers loading, empty, error, and success states; accessibility checked.
- [ ] No secrets or PII added to the repository or logs.
- [ ] Documentation and traceability matrix updated.
- [ ] PR reviewed and CI green.

---

## 19. Documentation Maintenance Rules

- Keep requirement IDs stable. Never renumber an approved requirement; deprecate it instead.
- Update the affected doc in the same PR as the code change.
- Record every academic/technical decision in `docs/decisions/`.
- Do not delete history; mark superseded sections clearly.
- Keep cross-references valid when renaming files or sections.
- Update `docs/16-TRACEABILITY-MATRIX.md` when adding/removing a requirement, page, endpoint, table, or test.
- Reference the specification section (e.g., "spec §12") when documenting a confirmed rule.

---

## 20. Open Decisions You Must Check First

These are unresolved at the documentation baseline. Details and impacts are in `docs/11-CALCULATION-LOGIC.md` §20 and `docs/02-REQUIREMENTS.md` §8.

1. Official student cohort / roster reconciliation (CIE-I 186, CIE-II 221, CIE-III 200 USNs). `OQ-01`
2. The 106 `#REF!` formula cells in `IA` rows 202 and 205–209. `OQ-02`
3. CO count and labels: CO1–CO5 vs CO1–CO6. `OQ-03`
4. CES Q6 behaviour (excludes rating categories 0 and 1). `OQ-04`
5. Summative source confirmation (CIE-I `S` column, max 50, target 60%). `OQ-05`
6. PO/PSO combined final grade and average-mapping-weight semantics. `OQ-07`
7. Missing / absent / withheld / exempt / zero mark denominator policy. `OQ-08`
8. Who may change weights/thresholds and the approval workflow. `OQ-09`
9. Whether "Branch" is an organizational level separate from "Department". `OQ-10`
10. Whether Student access is in first-release scope. `OQ-11`

This is the **first-check subset**. The complete register is `OQ-01`…`OQ-27` in `docs/02-REQUIREMENTS.md` §8, including CES→CO mapping (`OQ-06`), CIE-II/III maxima (`OQ-12`), summative level scope (`OQ-13`), report approval (`OQ-14`), survey anonymity (`OQ-15`), USN uniqueness (`OQ-16`), SSO (`OQ-17`), hosting (`OQ-18`), assignments (`OQ-19`), PO/PSO weights (`OQ-20`), co-teaching (`OQ-21`), HOD marks access (`OQ-22`), autosave (`OQ-23`), per-session attendance (`OQ-24`), survey response rate (`OQ-25`), blank CO averages (`OQ-26`), and attendance contribution (`OQ-27`).

**Do not implement a guess for any item above.**

---

## 21. Forbidden Actions

- Inventing or "cleaning up" academic formulas.
- Using Excel formula evaluation as the system of record.
- Building features without an approved phase and documented requirements.
- Moving, renaming, or editing reference PDFs/workbooks.
- Matching students by row position or name.
- Disabling tests, authorization, or audit logging to make a feature work.
- Hard-coding thresholds, weights, or CO counts.
- Auto-finalizing AI-generated action-plan text.
- Exposing student records publicly or in logs.
- Committing `.env`, secrets, or real student data.

---

## 22. Repository Map (Current State)

```text
CIE-CO-Attainment-Management-Platform/
├── AGENTS.md
├── README.md
├── .gitignore
├── docs/
│   ├── CIE_CO_Attainment_Platform_Specification.pdf   # official blueprint
│   ├── api/                                           # .gitkeep (future OpenAPI)
│   ├── decisions/                                     # .gitkeep (future ADRs)
│   └── 01-… through 16-…                              # this documentation set
├── reference/
│   └── README.md                                      # reference status register
├── backend/src/main/java/com/cie/attainment/          # empty package scaffolds
├── frontend/src/features/                             # empty feature scaffolds
└── infra/{ci,docker}/                                 # empty
```

- The workbook `reference/official-cie-workbook.xlsx` is **missing** (see `reference/README.md`).
- There are no build files (`pom.xml`, `package.json`) yet. Creating them is part of Phase 1, not the documentation phase.
- All source folders are `.gitkeep` placeholders. Do not treat their existence as an architecture mandate; follow `docs/07` and `docs/08`.

---

## 23. Quick Commandments

> Read first. Ask when pending. Implement exactly. Scope on the server. Round up as documented. Never guess a formula. Audit everything. Test the boundaries. Update the docs.
