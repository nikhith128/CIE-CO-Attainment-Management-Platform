# 12 — Testing Strategy

> **Document ID:** DOC-12
> **Status:** Baseline v1.0 — 2026-12-06.
> **Sources:** Official specification §20 (calculation design), §23 (QA), §29 (acceptance criteria); `AGENTS.md` §13.
> **Related:** [02 Requirements](02-REQUIREMENTS.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)

---

## 1. Objectives and Release Gates

The test strategy exists to prove three things:

1. **Academic correctness** — outputs match the approved rules and, ultimately, the official workbook.
2. **Safety** — permissions, scopes, imports, and data integrity cannot be bypassed.
3. **Reproducibility** — the same inputs and policy version always produce the same result and trace.

### 1.1 Release gates

| Gate | Criteria | Blocking |
|---|---|---|
| G1 — Unit correctness | All calculation branches and boundary vectors pass | Yes |
| G2 — Workbook parity | Approved reference dataset reproduces workbook values with zero unexplained differences | Yes (blocked until workbook supplied) |
| G3 — Authorization | Every role/scope/IDOR test passes | Yes |
| G4 — Import safety | Duplicate/unknown/over-range/formula-only/rollback tests pass | Yes |
| G5 — Report integrity | Exports correct, versioned, injection-safe, snapshot-stable | Yes |
| G6 — End-to-end | Faculty completes a course without re-entering data in multiple sheets | Yes |
| G7 — Performance | Agreed p95 targets met on representative rosters | Yes before production |
| G8 — Accessibility | WCAG 2.1 AA checks pass for implemented screens | Yes before production |
| G9 — Operations | Backup/restore drill, monitoring, and rollback verified | Yes before production |

> G2 cannot be signed off while `1BCS302-OOPJ.xlsx` is missing. Until then, parity tests run against synthetic fixtures derived from the spec, marked `[PENDING — WORKBOOK VERIFICATION]`.

---

## 2. Test Pyramid

```mermaid
flowchart TB
    E2E["E2E / UAT<br/>critical journeys"]
    API["API + contract tests<br/>status, schema, auth"]
    INT["Integration tests<br/>DB, transactions, jobs, imports"]
    UNIT["Unit tests<br/>calculation, validation, domain"]
    UNIT --> INT --> API --> E2E
```

| Level | Tool `[PROPOSED]` | Runs | Scope |
|---|---|---|---|
| Unit | JUnit 5 + AssertJ | Every commit | Calculation engine, validators, domain invariants, mappers |
| Integration | `@SpringBootTest` + Testcontainers (PostgreSQL) | Every PR | Repositories, transactions, migrations, job state, imports |
| API | `@WebMvcTest` / REST Assured | Every PR | Controllers, error envelope, pagination, security, OpenAPI schema |
| Contract | OpenAPI validation | Every PR | Request/response compatibility |
| Architecture | ArchUnit | Every PR | Module boundaries, no cyclic dependencies |
| E2E | Playwright/Cypress `[PROPOSED]` | Nightly + release | Faculty/HOD/admin/student journeys |
| Performance | k6/Gatling `[PROPOSED]` | Pre-release | Marks save, calculation, export |
| Security | OWASP ZAP + authorization suite | Pre-release | Auth, IDOR, uploads, headers |
| Accessibility | axe + manual | Pre-release | WCAG 2.1 AA |

---

## 3. Calculation Testing (Highest Priority)

### 3.1 Rules

- Calculation tests **must run without Spring, a database, or Excel**.
- Every formula ID in `11` §18 has direct tests.
- Use `BigDecimal` assertions that compare value and scale explicitly where scale is contractual.
- Never assert with `double` tolerance for exact rules.
- Every branch (guarded zero, null, absent, clamped range) has a test.
- Property-based tests are encouraged for monotonicity (e.g., higher earned marks never lower the percentage).

### 3.2 Boundary vectors (mandatory)

| Vector | Expected |
|---|---|
| CO percent `49.994` / `49.995` | `ROUNDUP` → `50.00`; level 1 |
| CO percent `50.00` | Level 1 |
| `59.99` | Level 1 |
| `60.00` | Level 2 |
| `69.99` | Level 2 |
| `70.00` | Level 3 |
| Target score `59.99` vs `60.00` | Numerator changes at 60 |
| Final raw `1.5601` | `1.57` |
| Final raw `1.5600` | `1.56` |
| Negative rounding (defensive) | Away from zero, documented |
| Denominator `0` | Guarded, no exception leak, warning recorded |
| All students absent | Guarded; policy-dependent denominator |
| One eligible student | Percentage 0 or 100, never `NaN` |
| No enrolled students | Empty result + warning, not a crash |

### 3.3 Formula test matrix

| Formula ID | Cases |
|---|---|
| `CIE_TOTAL_BESTOF_V1` | Each bundle wins; tie; empty bundle; all combinations for 3-question bundles |
| `ATTENDANCE_PERCENT_V1` | 0 conducted; attended = conducted; attended > conducted; negative |
| `STUDENT_CO_PERCENT_V1` | 0 max; full marks; zero marks; mixed COs; blank cells |
| `FORMATIVE_PERCENT_V1` | 0 eligible; all eligible above; none above; exact threshold |
| `LEVEL_THRESHOLD_V1` | 49.99/50/59.99/60/69.99/70 |
| `SUMMATIVE_PERCENT_V1` | 0 numeric scores; all above; exact target marks; above max |
| `DIRECT_CO_V1` | All level pairs 0–3 × 0–3 (16 cases) |
| `CES_QUESTION_PERCENT_V1` | All rating distributions; zero respondents |
| `CES_Q6_V1` | Both interpretations kept as separate policy variants; blocked by OQ-04 |
| `INDIRECT_CO_V1` | Each approved mapping shape; blocked by OQ-06 |
| `FINAL_CO_V1` | Rounding boundaries; 0/0; extremes 0 and 3 |
| `PO_CONTRIBUTION_V1` | Strength 0,1,2,3 × CO grade 0…3 |
| `PO_PERCENT_V1` | Max weight 0; single mapping; all strengths 3 |
| `PO_GRADE_V1` | Average weight semantics variants (blocked OQ-07) |
| `AVERAGE_ROW_V1` | Blank COs included/excluded per approved rule |

### 3.4 Golden dataset

- A **sanitized** fixture workbook/dataset is the parity oracle.
- It must include: one normal student, one absent, one withheld, one exempt, one zero, one full-marks, one blank cell, one CO with no mapping.
- Store the expected outputs as reviewed, versioned fixtures (JSON/CSV), not computed by the application under test.
- Record the workbook hash/version and the policy version alongside expectations.
- Differences are classified: `FORMULA_BUG`, `POLICY_DIFFERENCE`, `WORKBOOK_ERROR` (e.g., `#REF!`), `DATA_DIFFERENCE`. Only `FORMULA_BUG`/intended `POLICY_DIFFERENCE` may be fixed; `WORKBOOK_ERROR` requires the academic decision (OQ-02).

---

## 4. Unit Testing Standards

| Area | Must test |
|---|---|
| Domain invariants | attended ≤ conducted; weights sum; thresholds ordered; strength 0–3 |
| Validators | Required fields, ranges, labels, duplicates, cross-entity membership |
| Mappers | Entity ↔ DTO round-trip; null handling |
| Policy resolver | Active version selection; effective dates; immutable snapshots |
| Trace builder | Every field present; stable serialization |
| Import row parser | USN normalization; formula-only cells; numeric parsing; empty rows |
| Report metadata | Version/timestamp/page fields present |

- One behaviour per test; descriptive names (`rejectsMarkAboveQuestionMaximum`).
- No shared mutable fixtures between tests.
- No network access from unit tests.
- Coverage is a signal, not a target; calculation and authorization modules aim for high branch coverage.

---

## 5. Integration Testing

### 5.1 Database

- Run migrations on a fresh Testcontainers PostgreSQL for every pipeline.
- Assert constraints: unique marks, unique enrolment, FK restrict/cascade behaviour, partial unique current run.
- Assert decimal round-trips (`numeric` → `BigDecimal`) preserve scale.
- Test optimistic locking: concurrent update → one succeeds, one `409`.
- Test transaction rollback on import failure.

### 5.2 Job processing

- Enqueue → worker claims → succeeds; progress persisted.
- Worker crash/restart resumes or fails safely; no duplicate side effects.
- Retry with same `Idempotency-Key` returns the original result.
- Failed calculation preserves the prior successful run and marks the new one `FAILED`.
- Cancellation of a queued job; cancellation of a running job is rejected or safely stopped.

### 5.3 Import/export

- Valid roster preview → confirm → rows persisted.
- Duplicate USN → blocked with row detail.
- Unknown student → blocked (or warning only where policy allows; default blocked).
- Mark > max, negative, non-numeric → blocked.
- Formula-only cell without cached value → rejected.
- Forced failure mid-import → zero persisted rows.
- Export from snapshot → file metadata correct; formula injection neutralized.
- Large export streams without memory blow-up.

### 5.4 Survey and action plan

- Window enforcement (before open, after close).
- Duplicate response blocked; anonymous mode leaks no identity.
- Action-plan state machine: draft → submitted → under review → approved/returned; illegal transitions rejected.
- Reviewer cannot approve own submission when separation of duties applies.

---

## 6. API and Contract Testing

For every endpoint:

- Success status and schema.
- Validation failure → `400` with field details.
- Unauthenticated → `401`; unauthorized → `403` (or `404` where existence is sensitive).
- Not found → `404`.
- Conflict/optimistic lock → `409`.
- Business rule → `422` where documented.
- Pagination metadata correctness and stable sort.
- Idempotency replay behaviour.
- Correlation ID echoed.
- Unknown JSON property rejected.
- Locked resource write rejected.

**Contract tests**

- `docs/api/openapi.yaml` is the source of truth once authored.
- CI validates the implementation against the contract and fails on drift.
- Breaking changes require a version decision (API-01) and a migration note.

---

## 7. Authorization Test Matrix

Roles × resources × scopes. Every cell is asserted.

| Resource / action | ADMIN | HOD (own dept) | FACULTY (own course) | FACULTY (other course) | STUDENT (self) | STUDENT (other) |
|---|---|---|---|---|---|---|
| Read course | allow | allow | allow | deny | deny | deny |
| Edit COs | allow | deny/read | allow | deny | deny | deny |
| Edit marks | allow* | deny | allow | deny | deny | deny |
| Unlock marks | allow | deny | deny (unless granted) | deny | deny | deny |
| Run calculation | allow | deny | allow | deny | deny | deny |
| Read CO attainment | allow | allow | allow | deny | deny | deny |
| Read own report | allow | allow | allow | deny | allow | deny |
| Export report | allow | allow | allow | deny | deny | deny |
| Submit survey | — | — | — | — | allow | deny |
| Review action plan | allow | allow | deny (own) | deny | deny | deny |
| Read audit log | allow | own dept | deny | deny | deny | deny |
| Manage policy | allow | deny | deny | deny | deny | deny |

`*` Admin edit of locked marks requires `marks:unlock` + reason + audit.

**IDOR tests (mandatory)**

- Guess another course ID in every course-scoped endpoint → denied.
- Guess another student ID in report/drill-down → denied or `404`.
- Guess another department's action plan/review item → denied.
- Guess another institution's records → denied.
- Tamper with role/scope claims → denied.
- Replay a signed download URL after expiry → `410`.

---

## 8. Performance and Load Testing

| Scenario | Representative data `[PENDING]` | Target `[PROPOSED]` |
|---|---|---|
| Marks grid load | 250 students × 30 questions | p95 < 2 s |
| Marks save (bulk 250 rows) | 250 students × 10 questions | p95 < 3 s |
| Calculation run | 250 students, 6 COs, 12 POs/PSOs | p95 < 60 s (async) |
| Report export | 250 students, XLSX+PDF | p95 < 120 s (async) |
| Dashboard read | 10 courses, 3 terms | p95 < 1 s |
| Audit search | 1M rows | p95 < 2 s with filters + pagination |

Rules:

- Benchmarks run on production-like hardware, not a laptop.
- No unbounded query; every list is paginated.
- Load tests must include concurrent marks saves to exercise locking.
- Slow-query logging and `EXPLAIN` review for new high-traffic queries.

---

## 9. Security Testing

- Authentication: credential stuffing, lockout, reset token reuse, session fixation, logout invalidation.
- Authorization: full matrix + IDOR (above).
- Upload: wrong MIME, macro-enabled workbook, zip bomb, oversized file, path traversal, malware stub.
- Injection: SQLi via filters/sort; XSS via student names and observations; CSV/XLSX formula injection.
- Headers: HSTS, CSP, frame-ancestors, content-type options.
- CSRF if cookie-based auth.
- Rate limiting and `429` behaviour.
- Error leakage: no stack traces, DSNs, or SQL.
- Dependency/container scan in CI.
- Secrets scan; no `.env` committed.
- PII review of logs and metrics labels.

---

## 10. Accessibility and UX Testing

- WCAG 2.1 AA: contrast, focus visibility, labels, keyboard order, error announcements.
- Marks grid: full-row keyboard entry, visible focus, screen-reader cell context, paste validation.
- Status: text + icon + colour (grayscale check).
- Forms: inline errors linked to fields; summary on submit.
- Tables: captions, header scopes, sortable indicators.
- Responsive: desktop/laptop/tablet; grid horizontal scroll only within the grid.
- Empty/loading/error/success states for every async view.
- Destructive/publish/lock actions require confirmation.

---

## 11. End-to-End Scenarios

1. **Admin setup** — institution, department, year, semester, section, users, roles, policy draft.
2. **Course setup** — course, COs, faculty, PO/PSO, mappings, assessment structure.
3. **Roster** — import, reconcile, fix duplicates, confirm.
4. **Marks** — enter/paste, validate, save, lock; attempt edit after lock; audited unlock.
5. **Calculation** — run, review trace, drill down to a student/question.
6. **Survey** — publish, respond, close, analytics, Q6 rule label.
7. **Attainment** — CO and PO/PSO dashboards, target/gap, average row.
8. **Action plan** — auto-detect weak outcomes, draft, edit, submit, HOD return, revise, approve.
9. **Reports** — export XLSX/PDF, verify metadata/version/page numbers, re-download snapshot.
10. **Governance** — change a threshold, preview impact, approve new policy, recalculate, compare history.
11. **Failure paths** — failed import rollback, failed calculation preserves prior run, expired download.

Each scenario has explicit expected data and is automated where practical; manual UAT uses the same script.

---

## 12. Regression and Test Data Management

- Every fixed defect gets a regression test referencing the issue and requirement ID.
- Golden fixtures are reviewed like code and versioned.
- Test data is **synthetic or sanitized**; no real student PII in the repository.
- Fixtures cover: normal, boundary, absent/withheld/exempt, duplicate, unknown, unmapped, large roster.
- Seed scripts are deterministic.
- Tests must not depend on execution order or wall-clock time; inject a clock.
- Flaky tests are fixed or quarantined with an owner and expiry — never silently skipped.

---

## 13. CI Pipeline (Proposed)

```mermaid
flowchart LR
    A["Lint + format"] --> B["Unit tests"]
    B --> C["Architecture tests"]
    C --> D["Integration tests<br/>Testcontainers"]
    D --> E["API/contract tests"]
    E --> F["Security scan"]
    F --> G["Build artefacts"]
    G --> H["E2E (nightly)"]
    G --> I["Performance (pre-release)"]
```

| Stage | Required on PR | Required on main |
|---|---|---|
| Lint/format | yes | yes |
| Unit | yes | yes |
| Architecture | yes | yes |
| Integration | yes | yes |
| API/contract | yes | yes |
| Dependency/secret scan | yes | yes |
| E2E | no (nightly) | yes |
| Performance | no | pre-release |
| Accessibility | no | pre-release |

- No merge with failing tests.
- No disabling a failing test to pass a build.
- Coverage and test reports published as artefacts.

---

## 14. Defect Severity and Exit Criteria

| Severity | Example | Handling |
|---|---|---|
| S1 — Critical | Wrong attainment result, data loss, auth bypass | Stop release; fix + regression test |
| S2 — High | Import corruption, missing audit, broken report version | Fix before release |
| S3 — Medium | UI validation gap, slow non-critical query | Fix or schedule with approval |
| S4 — Low | Cosmetic, copy | Backlog |

**Exit criteria for a phase**

- All Must requirements in scope have passing tests.
- No open S1/S2.
- Parity differences all classified and approved.
- Authorization matrix green.
- Documentation and traceability updated.

---

## 15. Open Testing Decisions

| ID | Decision | Impact |
|---|---|---|
| TST-01 | Representative roster size and p95 targets | Performance gates |
| TST-02 | Approved reference dataset / workbook hash | Parity gate G2 |
| TST-03 | Browser/device support matrix | E2E and accessibility scope |
| TST-04 | E2E tool choice | CI setup |
| TST-05 | Whether student journeys are in first release (OQ-11) | E2E scope |
| TST-06 | Sanitization procedure for the official workbook | Fixture creation |

---

## 16. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial test strategy: pyramid, calculation boundaries, parity, authorization matrix, performance, security, accessibility, E2E, CI gates. |
| 1.1 | 2026-12-06 | Documentation audit: corrected source-section citation. |

**Related documents:** [02 Requirements](02-REQUIREMENTS.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)