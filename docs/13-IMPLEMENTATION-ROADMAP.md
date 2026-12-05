# 13 — Implementation Roadmap

> **Document ID:** DOC-13
> **Status:** Baseline v1.0 — 2026-12-06. Phases follow the official specification §27. Durations and team assumptions are `[PROPOSED]`.
> **Sources:** Official specification §27 (delivery roadmap), §30 (recommended build order), §26 (pilot); `AGENTS.md` §17–§18.
> **Related:** [02 Requirements](02-REQUIREMENTS.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [12 Testing](12-TESTING-STRATEGY.md) · [15 Deployment](15-DEPLOYMENT-GUIDE.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)

---

## 1. Roadmap Principles

1. **Decisions before code.** Phase 0 exists because the workbook is missing and academic choices in the open-question register (OQ-01…OQ-27) are unresolved. Building a formula on a guess is a defect.
2. **Calculation before screens.** The calculation engine and its tests are proven before report UI is built (spec §30).
3. **One vertical slice at a time.** Each phase delivers usable behaviour across DB → API → UI → tests, not a layer in isolation.
4. **No phase skipping.** A later phase may be prototyped, but not merged, until the prior gate passes.
5. **Documentation moves with code.** Every phase updates the relevant docs and the traceability matrix.
6. **Pilot before rollout.** One course, one faculty group, compare against the workbook, then expand (spec §26).

---

## 2. Phase Overview

```mermaid
flowchart LR
    P0["Phase 0<br/>Decisions & references"] --> P1["Phase 1<br/>Foundation"]
    P1 --> P2["Phase 2<br/>Assessments & marks"]
    P2 --> P3["Phase 3<br/>Calculation engine"]
    P3 --> P4["Phase 4<br/>Reporting"]
    P4 --> P5["Phase 5<br/>Survey & PO/PSO"]
    P5 --> P6["Phase 6<br/>Action plan & approvals"]
    P6 --> P7["Phase 7<br/>Hardening & rollout"]
```

| Phase | Outcome | Depends on | Gate |
|---|---|---|---|
| 0 | Approved academic decisions + reference dataset | — | Decisions signed |
| 1 | Login, structure, courses, roster, audit | 0 | Admin can set up a course |
| 2 | Assessments, marks grid, imports, attendance, lock | 1 | Faculty can enter/lock marks |
| 3 | Deterministic engine + parity tests | 2 | G1 + G2 |
| 4 | Reports, dashboards, snapshots, exports | 3 | G5 |
| 5 | CES, indirect attainment, PO/PSO | 4 | Survey + PO/PSO parity |
| 6 | Gap detection, action plans, HOD review | 5 | Review workflow tested |
| 7 | Security, performance, accessibility, pilot, release | 6 | All gates |

---

## 3. Phase 0 — Decisions and Reference Data

**Goal:** remove the blockers that would force guessed formulas.

**Work**

- Obtain and safely store the official workbook `1BCS302-OOPJ.xlsx`; record hash and version.
- Sanitize student data for fixtures; build the golden dataset.
- Reconcile rosters (CIE-I 186, CIE-II 221, CIE-III 200; CIE-III mismatch).
- Investigate 106 `#REF!` cells in `IA` rows 202, 205–209.
- Confirm: CO count (OQ-03), Q6 (OQ-04), summative source (OQ-05), CES→CO mapping (OQ-06), PO/PSO semantics (OQ-07), missing-mark policy (OQ-08), policy governance (OQ-09), branch (OQ-10), student scope (OQ-11), CIE-II/III maxima (OQ-12), summative level scope (OQ-13), report approval (OQ-14), anonymity (OQ-15), USN scope (OQ-16), SSO (OQ-17), hosting (OQ-18), assignments (OQ-19), PO/PSO weights (OQ-20).
- Write ADRs in `docs/decisions/` using the template in `11` Appendix D.

**Deliverables**

- [ ] Sanitized reference dataset + expected outputs
- [ ] Completed open-question register
- [ ] Approved ADRs for every formula-affecting decision
- [ ] Signed `reference/README.md` status update

**Exit gate:** every `[PENDING]` item that blocks Phase 3 has an APPROVED decision, or is explicitly deferred with a fail-closed behaviour.

> Phase 1 can start in parallel for structure/auth work that does not depend on academic rules. Phase 3 cannot start until Phase 0 formula decisions are approved.

---

## 4. Phase 1 — Foundation

**Goal:** an administrator can set up an institution, term, department, users, course, COs, and roster.

**Scope (spec §27)**

- Login/logout, password reset, roles, scopes, `/me`.
- Institution, departments (branches only if OQ-10 approved), academic years, semesters, sections.
- Users, roles, scope assignment, last-admin protection.
- Courses, course faculty, COs, POs/PSOs (definitions).
- Student master, roster import (preview/validate/confirm), enrolment.
- Audit framework and correlation IDs.
- Skeleton CI: lint, unit, integration, migrations, secret scan.
- `docs/api/openapi.yaml` started for implemented endpoints.

**Backend:** `auth`, `institution`, `course`, `student`, `audit`, `common`, `excel` (roster), `jobs` (skeleton).
**Frontend:** login, layout, admin setup pages, roster import.
**DB:** migrations V001–V006 (+ V015 audit subset).

**Acceptance**

- Admin creates a course with COs and imports a roster; duplicates/unknowns are reported; import is transactional.
- Faculty sees only assigned courses; HOD only their department; unauthorized ID access is denied.
- Audit records exist for user/role/course/roster changes.

**Exit gate:** FR-AUTH, FR-INST, FR-USER, FR-COURSE (setup), FR-STU, FR-AUDIT (foundation) pass their tests.

---

## 5. Phase 2 — Assessments and Marks

**Goal:** faculty configure assessments and record marks without Excel.

**Scope (spec §27)**

- Assessment CRUD, types, lifecycle, templates.
- Question/sub-question builder, choice groups (best-of/mandatory/all/custom), maxima.
- Question→CO mapping and coverage validation.
- Publish/lock/unlock with authorization + audit.
- Marks grid: roster rows × questions, keyboard, paste, dirty/saved state, validation.
- Bulk save, optimistic concurrency, conflict handling.
- Marks import (preview/validate/confirm/rollback) and export.
- Attendance entry (conducted/attended; derived percentage).
- CO→PO/PSO mapping matrix editor (store; calculation in Phase 5).
- Calculation staleness flags on edits (engine in Phase 3).

**Backend:** `assessment`, `marks`, `excel` (marks), `notification` (basic).
**Frontend:** assessment builder, marks grid, mapping editor, attendance.
**DB:** V007–V008, V011.

**Acceptance**

- CIE-I/II/III structures are configurable, not hard-coded.
- Paste validates before save; over-max/negative/non-numeric blocked.
- Locked marks are read-only; unlock is audited with a reason.
- Roster import and marks import roll back completely on failure.
- No silent overwrite on concurrent edit.

**Exit gate:** FR-ASSESS, FR-MARKS, FR-EXCEL (import), FR-COMAP, FR-ATT pass; G4 import safety green.

---

## 6. Phase 3 — Calculation Engine

**Goal:** one deterministic, versioned engine with traces and proven parity.

**Scope (spec §27, §30)**

- Calculation package with no web/DB/POI dependency.
- Configured CIE totals (best-of groups).
- Student CO earned/max/percentage (denominator policy applied).
- Formative and summative attainment + levels.
- Direct CO, indirect CO (approved CES rule), final CO.
- Averages with approved blank handling.
- Policy versioning, activation, impact preview.
- Immutable runs, traces, staleness, supersession, async execution.
- Parity harness against the golden dataset.
- Policy seed as `DRAFT`; activation only after approval.

**Backend:** `calculation`, `configuration`, `jobs` (worker), `attainment` (read model start).
**Frontend:** calculation run/status, policy admin, trace viewer (basic).
**DB:** V009–V010.

**Acceptance (spec §29)**

- Assessment totals match approved test cases for every choice combination.
- Student CO earned/max/percentage/level match approved calculations.
- Formative/summative/direct/indirect/final match reference tests.
- `ROUNDUP` boundary vectors pass; no `HALF_UP`.
- Same inputs + policy version → identical output and `inputHash`.
- Recalculation creates a new run; history is immutable.
- Zero denominators, no students, absent/withheld/exempt are guarded per approved policy.

**Exit gate:** gates G1 and G2. **No report UI work merges before G2.**

---

## 7. Phase 4 — Reporting and Dashboards

**Goal:** approved results become usable reports and exports.

**Scope (spec §27)**

- Student performance report (marks, attendance, CO metrics, weak COs).
- CIE assessment report (metadata, totals, best-of breakdown, mapping, statistics).
- CO attainment report + dashboard (formative/summative/direct/indirect/final, average, target/gap).
- Drill-down: CO → students → questions → marks.
- Immutable report snapshots with version/timestamp.
- Export center: XLSX, PDF, CSV (as approved), async jobs, signed downloads.
- Metadata: course, term, generated time, policy/calculation version, page numbers.
- Formula-injection sanitization; branding/template configuration.

**Backend:** `reporting`, `excel` (writers), `storage`, `jobs`.
**Frontend:** dashboards, report views, export center.
**DB:** V014.

**Acceptance**

- Report values equal the calculation run they reference.
- Re-downloading a snapshot returns identical content; regeneration creates a new snapshot.
- Exports include version and metadata; no stale formulas or `#REF!`.
- No report renders from unapproved/incomplete runs.
- Large exports are asynchronous and do not block the UI.

**Exit gate:** gate G5; FR-REPORT (CO/course/student) and FR-COAT pass.

---

## 8. Phase 5 — Survey and PO/PSO

**Goal:** CES collection feeds indirect attainment and PO/PSO reporting.

**Scope (spec §27)**

- Survey template builder, rating scale, publish/close window.
- Response submission, duplicate control, anonymity mode.
- Analytics: counts, distribution, percentages, level, response rate.
- Q6 rule implemented **only as approved** (OQ-04).
- CES→CO mapping (OQ-06) drives indirect CO.
- CO→PO/PSO mappings finalized; direct/indirect PO/PSO calculation.
- PO/PSO report and export; combined grade only if approved (OQ-07).

**Backend:** `survey`, `calculation` (indirect/PO), `reporting`.
**Frontend:** survey builder, student survey, analytics, PO/PSO dashboard.
**DB:** V012 (+ V011 finalized).

**Acceptance**

- Responses rejected outside the window; duplicate blocked; anonymous mode leaks no identity.
- Survey percentages/levels match approved rules; Q6 interpretation labelled.
- PO/PSO contributions, weighted sums, maxima, percentages, grades match reference tests.
- Direct and indirect PO/PSO remain separate unless a combined grade is approved.
- Zero mapping and strength 0–3 cases pass.

**Exit gate:** FR-SURVEY, FR-PO pass; survey/PO parity signed off.

---

## 9. Phase 6 — Action Plans and Approvals

**Goal:** weak outcomes produce reviewed, tracked actions.

**Scope (spec §27)**

- Gap detection (CO/PO/PSO) with explicit units.
- Draft observation grounded in measured evidence (AI optional, draft-only).
- Faculty edit/submit; required fields; audit.
- HOD review queue, approve/return with mandatory comments; separation of duties.
- Action owner, due date, status, progress; next-cycle action taken/change observed.
- Previous-cycle retention and comparison.
- Notifications for review decisions and missing data.

**Backend:** `actionplan`, `notification`, `reporting`.
**Frontend:** action plan editor, review queue, follow-up view.
**DB:** V013.

**Acceptance**

- Gap = target − observed with unit labelled; no mixed-scale subtraction.
- AI text never auto-finalized; metadata stored if used.
- Illegal state transitions rejected; return requires a comment.
- HOD cannot approve own plan; approved items locked against silent edits.
- Action effectiveness recorded and comparable to the next cycle.

**Exit gate:** FR-ACTION, FR-REVIEW, FR-NOTIF pass.

---

## 10. Phase 7 — Hardening and Rollout

**Goal:** a secure, accessible, operable release with a controlled pilot.

**Scope (spec §26–§27, §29)**

- Full security review (OWASP), penetration/authorization regression.
- Performance tuning against agreed targets; index/query review.
- Backup/restore drill; retention enforcement.
- Accessibility audit (WCAG 2.1 AA) and fixes.
- Observability: dashboards, alerts, job monitoring, audit review.
- Runbooks: deploy, rollback, incident, restore, policy change.
- Pilot: one course, one faculty group; reconcile roster; compare against workbook; collect feedback.
- Training materials and role-based onboarding.
- Production release with rollback plan.

**Acceptance**

- All release gates G1–G9 pass.
- Pilot outputs reconcile to the workbook with zero unexplained differences.
- Restore drill succeeds within the agreed RTO.
- No open S1/S2 defects.

**Exit gate:** production approval by project owner + academic owner.

---

## 11. Dependencies and Critical Path

```mermaid
flowchart TD
    A["Workbook + roster decisions"] --> B["Reference dataset"]
    B --> C["Calculation spec + tests"]
    C --> D["Phase 3 parity"]
    D --> E["Phase 4 reports"]
    E --> F["Phase 5 survey/PO"]
    F --> G["Phase 6 action plan"]
    A --> H["Phase 1 foundation"]
    H --> I["Phase 2 assessments/marks"]
    I --> C
```

- **Critical path:** workbook decisions → reference dataset → engine → parity → reports → survey/PO → action plan → pilot.
- Phase 1/2 can proceed in parallel with decision-making only for non-formula work.
- Any change to thresholds/weights after Phase 3 requires a new policy version and re-running parity.
- Hosting decision (OQ-18) blocks Phase 7, not earlier phases.

---

## 12. Team and Effort Assumptions `[PROPOSED]`

> Indicative only; confirm with the project owner. Do not treat as a commitment.

| Role | FTE | Focus |
|---|---|---|
| Backend engineer(s) | 1–2 | Modules, engine, jobs, security |
| Frontend engineer | 1 | Grid, dashboards, forms |
| QA engineer | 1 | Automation, parity, security |
| Academic owner | part-time | Decisions, fixture approval, UAT |
| DevOps | part-time | CI/CD, environments, monitoring |
| Designer | part-time | Design system, accessibility |

| Phase | Indicative duration |
|---|---|
| 0 | 1–3 weeks (depends on workbook + decisions) |
| 1 | 2–3 weeks |
| 2 | 3–4 weeks |
| 3 | 3–5 weeks (parity is the risk) |
| 4 | 2–3 weeks |
| 5 | 2–3 weeks |
| 6 | 2 weeks |
| 7 | 2–3 weeks + pilot |

**Do not compress Phase 0/3.** They carry the highest correctness risk.

---

## 13. Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Workbook never supplied | Parity unprovable | Escalate; keep Phase 3 gated; use spec-derived fixtures marked pending |
| Conflicting roster lists | Wrong cohort/results | Reconcile by USN; official cohort decision (OQ-01) |
| `#REF!` cells hide data | Invalid IA formulas | Investigate; exclude invalid rows only by decision (OQ-02) |
| Formula ambiguity (Q6, summative, PO) | Wrong attainment | ADRs before coding; policy switches; fail closed |
| Scope creep (Excel clone) | Delay | Configurable workflow, not cell-for-cell clone |
| Large rosters slow the grid | Poor adoption | Pagination/virtualisation, bulk save, load tests |
| Report drift from calculation | Trust loss | Reports read snapshots only; no independent recalculation |
| Permission gaps | Data exposure | Deny by default; full matrix + IDOR tests |
| Policy change after go-live | Inconsistent history | Versioning + impact preview + recalculation |
| Single-person knowledge | Bus factor | Documentation, ADRs, pairing, runbooks |

---

## 14. Scope Guardrails

**In scope (first release):** the phases above, four roles, CIE/CO/PO/PSO/CES/action plan, import/export, audit.

**Out of scope unless approved:** microservices, native mobile app, real-time collaborative editing, AI auto-finalization, multi-institution SaaS tenancy, LMS integration, biometric attendance, arbitrary formula scripting, Excel as a live engine.

**Optional later:** per-session attendance, email notifications, SSO, student portal enhancements, advanced analytics.

---

## 15. Phase Completion Checklist

For every phase:

- [ ] Scope matches this roadmap and the requirement IDs.
- [ ] DB migrations reviewed and forward-only.
- [ ] API contract updated; error codes registered.
- [ ] Server-side authorization + scope tests.
- [ ] Unit/integration/boundary tests pass.
- [ ] Audit logging present for mutations.
- [ ] UI states (loading/empty/error/success) implemented.
- [ ] Accessibility checked.
- [ ] Docs + traceability matrix updated.
- [ ] No open S1/S2; risks updated.

---

## 16. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial roadmap: Phase 0 decisions, Phases 1–7 from spec §27, gates, dependencies, risks, scope guardrails. |
| 1.1 | 2026-12-06 | Documentation audit: corrected pilot/phase-7 specification citations. |

**Related documents:** [02 Requirements](02-REQUIREMENTS.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [12 Testing](12-TESTING-STRATEGY.md) · [14 Git](14-GIT-COLLABORATION.md) · [15 Deployment](15-DEPLOYMENT-GUIDE.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)