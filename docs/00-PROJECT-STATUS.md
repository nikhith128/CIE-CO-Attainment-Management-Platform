# 00 — Project Status & Progress Report

> **Document ID:** DOC-00
> **Report date:** 2026-12-10
> **Repository snapshot:** `main` @ `aabc37e` (17 commits)
> **Status label:** Informational snapshot — not a requirements document.
> **Supersedes:** the "documentation only" statement in `AGENTS.md` §1 and §22 (see §8 — action required).

This document records **what has actually been built and committed so far**, with evidence.
It is a factual inventory, not a plan. Forward-looking items live in
[13 Implementation Roadmap](13-IMPLEMENTATION-ROADMAP.md).

---

## 1. Where the project actually stands

The project has moved past the documentation phase. As of commit `aabc37e`:

| Area | State | Evidence |
|---|---|---|
| Documentation set (`01`–`16`) | ✅ Complete baseline | 16 numbered docs, ~480 KB, plus the 60 KB specification PDF |
| Decision records (ADRs) | ✅ 10 written | `docs/decisions/ADR-001` … `ADR-010` |
| Database schema | ✅ 14 Flyway migrations | `backend/src/main/resources/db/migration/V1`…`V14` |
| Backend API | ✅ Phase 1 foundation + policy config | 201 Java files, ~13.8k lines, PR #1 merged |
| Automated tests | ✅ 214 tests, 0 failures | 45 surefire suites, `backend/target/surefire-reports` |
| Frontend | ⚠️ Exists, **not merged** | Branch `origin/cie-frontend` (1 commit ahead, 15 behind `main`) |
| Official reference workbook | ❌ Still missing | `reference/` contains only `README.md` |
| Committed OpenAPI contract | ❌ Not generated to file | `docs/api/` is still `.gitkeep`; springdoc serves it at runtime |
| Open academic decisions | ❌ 27 unresolved | `docs/02` §8, `OQ-01`…`OQ-27` |

**In one line:** the *structure* layer (auth, RBAC, academic setup, course config, policy versioning,
audit, idempotency, database) is built and test-covered; the *academic* layer (assessments, marks,
calculation, attainment, survey, reporting) has not been started — correctly blocked on Phase 0 decisions.

---

## 2. Timeline — what was committed, in order

| # | Commit | What it delivered |
|---|---|---|
| 1 | `c5510ff` | Initial commit |
| 2 | `ad43bd8` | Repository structure, docs folder, `.gitignore` |
| 3 | `633deda` | Full documentation baseline (`01`–`16`) |
| 4 | `dd52068` | Fix specification citations, add PO/CES reference labels |
| 5 | `497c603` | Database migration SQL files (`V1`–`V11`) |
| 6 | `7703be7` | Backend skeleton + Spring Security baseline |
| 7 | `279dafe` | JDK 21 selection and test command documented |
| 8 | `6157731` | Shared error envelope, correlation ID, pagination |
| 9 | `48517ea` | Audit trail helper + idempotency key handling |
| 10 | `71f402b` | JWT sign-in, sign-out, `/me`, account lockout |
| 11 | `2d5070a` | Role permissions and resource-scope enforcement |
| 12 | `a029c28` | Setup APIs: department, academic year, semester, section, course catalogue |
| 13 | `0491254` | Course detail, faculty assignment, configurable COs |
| 14 | `c08dfd4` | Calculation policy versioning: draft / validate / approve / retire |
| 15 | `5932d94` | Security hardening, retention purge, boundary tests, PostgreSQL IT profile |
| 16 | `9db4fed` | **PR #1 merged** — `feature/member1-foundation-security` → `main` |
| 17 | `aabc37e` | Forward-only DB corrections: `calculation_runs`, constraint/index fixes |

Work was delivered through **PR #1**, reviewed and merged (see `docs/14` branch/commit rules being followed:
Conventional Commits, `feature/…` branch, squash-style merge).

---

## 3. Backend — what is implemented

### 3.1 Cross-cutting foundation (`common`, `audit`, `config`)

- **Error envelope** — single `GlobalExceptionHandler` producing `timestamp, status, code, message, details[], correlationId, path`; stable `ErrorCode` catalogue (`MARKS_EXCEEDS_MAX`-style machine-readable codes).
- **Correlation ID** — `CorrelationIdFilter`, propagated into logs and error responses.
- **Pagination** — `PageRequestFactory` (0-based `page`, `size`, whitelisted `sort` via `SqlSort`), `PageResponse` with `totalElements` / `totalPages`.
- **Idempotency** — `Idempotency-Key` filter with request fingerprint, TTL, replayed response storage; DB-backed via `V12`.
- **Audit trail** — `AuditService` (runs inside the caller's transaction), actor/IP capture, payload sanitizer that blocks PII leakage, `audit_*` tables.
- **Security defaults** — stateless Spring Security config, CORS allow-list, **BCrypt** password encoding (Argon2id remains `[PENDING]` per `docs/08`, and a hash migration would need a rehash path), security-headers test coverage.

### 3.2 Authentication (`auth`)

- JWT (HS256) sign-in / sign-out / `/api/auth/me`, token revocation via a revoked-token table.
- Login attempt tracking with lockout (`login_attempts`), scheduled retention purge.
- MFA hook (`APP_AUTH_MFA_REQUIRED`) returning `401 AUTH_MFA_REQUIRED` — deliberately not a real MFA implementation.
- One-time bootstrap runner for the first `SYSTEM_ADMIN` (disabled unless env vars are set).

### 3.3 Authorization (`auth/permission`)

- Role catalogue: `SYSTEM_ADMIN`, `HOD_REVIEWER`, `COURSE_FACULTY`, `STUDENT`.
- Permission enum + `RolePermissionCatalog` mapping, deny-by-default.
- Scope enforcement service: `requireCourse`, `requireDepartment`, `requireInstitution`, `requireAnyCourseRead`, `requireSelf` — i.e. IDOR defences, not just route guards.
- Covered by `AuthorizationServiceTest` and `RolePermissionCatalogTest`.

### 3.4 Academic setup (`institution`, `course`)

| Endpoint group | Capability |
|---|---|
| Departments | create / list / update, institution-scoped |
| Academic years | create / list, status lifecycle |
| Semesters | create / list, tied to academic year |
| Sections | create / list, tied to semester + department |
| Course catalogue | create / list / detail / update |
| Course faculty | assign / list / remove |
| Course outcomes | create / reorder / list, configurable count (**not hard-coded to CO1–CO5/6**) |

### 3.5 Calculation policy configuration (`configuration`)

This is the governance shell around the calculation engine — **not** the engine itself.

- `calculation_policy_versions` with `DRAFT → APPROVED → RETIRED` lifecycle.
- Draft / update / validate / approve / retire endpoints.
- `CalculationPolicyValidator` enforces invariants on thresholds, weights, rounding mode.
- Enumerated rule hooks already modelled: `MarkInclusionRule`, `CoAverageBlankRule`, `PoPsoCombineRule`, `PolicyRoundingMode`.
- Explicitly documented in ADR-008 as *configuration only* — all attainment formulas remain in the `calculation` package, which is still empty.

### 3.6 Tests

```
Suites:        45
Tests:        214
Failures:       0
Errors:         0
Skipped:        0
```

Coverage spans: auth flows (web slice), JWT filter, authorization/scope, RBAC catalogue,
audit + sanitizer, idempotency, pagination/sorting, normalisation, error handler,
institution setup APIs, course management APIs, policy service/validator/repository,
architecture-boundary test, OpenAPI smoke test, security defaults.

One **PostgreSQL-backed integration test** exists — `PostgresFlywayAndLifecycleIT` — behind the
`integration` Maven profile (`.\mvnw.cmd verify -Pintegration`). It runs Flyway `V1`–`V14` against a
real PostgreSQL and has **not yet been confirmed green in this report** because no running database
was available at snapshot time. That is the single most important unverified item (§6).

---

## 4. Database — what exists

14 forward-only Flyway migrations:

| Migration | Contents |
|---|---|
| `V1` | Conventions and helper functions |
| `V2` | Core identity (institution, users, roles, grants) |
| `V3` | Courses, students, enrolment |
| `V4` | Audit trail and survey tables |
| `V5` | Assessments, questions, marks |
| `V6` | Policy versions, CO/PO–PSO mapping versions |
| `V7` | Attainment results |
| `V8` | Action plans and report snapshots |
| `V9` | Indexes and views |
| `V10` | Reference/seed data |
| `V11` | 52 KB of column comments |
| `V12` | Member 1 auth + idempotency tables |
| `V13` | `calculation_runs` |
| `V14` | Constraint and index corrections after schema audit |

Notes:
- The schema is **ahead of the code** — tables for marks, assessments, results, action plans and
  snapshots exist but have no corresponding Java modules yet.
- `V13`/`V14` are corrections applied under ADR-010 (forward-only; earlier migrations were not edited retroactively). This is the correct procedure and worth preserving.
- The schema is still labelled **provisional** (ADR-001) relative to the still-missing workbook.

---

## 5. Frontend — exists on a branch, not on `main`

`main`'s `frontend/` directory contains **only `.gitkeep` scaffolds**.

A real SPA exists on `origin/cie-frontend` / `origin/your-branch-name`
(1 commit ahead, 15 behind `main`), and is checked out locally at
`D:\CIE & CO ATTAINMENT MANAGEMENT PLATFORM\cie-frontend-preview`:

- **Stack:** React 19.3, TypeScript 6.0, Vite 8.4, React Router 7.
- **Implemented:** login page + auth context + protected routes, app shell (sidebar/header/navigation
  config), dashboard page, reusable UI (`DataTable`, `GlassCard`, `StatCard`, `StatusBadge`),
  SVG charts (`AttainmentRingChart`, `CoAttainmentChart`), design tokens, API client + endpoints module,
  placeholder pages for unbuilt features.
- **Gaps:** no test files, no test runner configured, no `docs/` updates accompanying the UI work,
  dashboard reads a `dashboardApi.ts` (13 KB) whose data source is not yet a real backend endpoint,
  and the branch is 15 commits behind `main` so it predates course/policy APIs.

**Assessment:** useful UI/UX groundwork and design direction, but it is not deployable behaviour and
must not be treated as an approved frontend implementation until rebased and connected to the real API.

---

## 6. What is NOT done

Ordered by risk, most important first.

1. **The official workbook is still missing.** `reference/official-cie-workbook.xlsx` is absent, so
   there is no golden dataset and **no Excel-parity baseline**. Every calculation test in `docs/12` that
   matters is therefore blocked. This is the project's number one blocker and has been since day one.
2. **The calculation engine does not exist.** `backend/.../calculation/` holds only `.gitkeep`. No
   formula, no `ROUNDUP` implementation, no trace object, no boundary tests. This is the core product
   and it has zero lines of code.
3. **Assessments and marks are unbuilt.** Empty packages: `assessment`, `marks`, `excel`, `survey`,
   `attainment`, `reporting`, `actionplan`, `student`, `storage`, `jobs`, `notification`.
   No roster import, no marks grid, no Excel layer at all.
4. **The PostgreSQL integration test is unverified in this snapshot.** Flyway `V1`–`V14` has never been
   confirmed to apply cleanly end-to-end by this report.
5. **No committed OpenAPI contract.** `docs/api/openapi.yaml` does not exist. The contract is only
   generated at runtime by springdoc, which means `docs/16` traceability cannot be checked mechanically.
6. **No CI pipeline.** `infra/ci/` and `infra/docker/` are empty `.gitkeep` dirs. Every gate in
   `docs/12` is currently enforced by humans, not automation.
7. **All 27 open questions are still open.** See §7.
8. **No seeded/runnable environment.** No local docker-compose, no demo data beyond `V10` seeds.
9. **`AGENTS.md` is factually stale** — it still says no application source exists (§8).

---

## 7. Decisions still blocking progress

Phase 3 (calculation) cannot start until these are approved. Full register is `docs/02` §8.

| ID | Question | Blocks |
|---|---|---|
| `OQ-01` | Cohort reconciliation (CIE-I 186, CIE-II 221, CIE-III 200 USNs) | Reference dataset, parity tests |
| `OQ-02` | 106 `#REF!` cells in `IA` rows 202, 205–209 | Trust in the workbook as source |
| `OQ-03` | CO count/labels — CO1–CO5 vs CO1–CO6 | CO structure, attainment tables |
| `OQ-04` | CES Q6 excluding ratings 0 and 1 | Indirect attainment |
| `OQ-05` | Summative source (CIE-I `S` column, max 50, target 60%) | Direct attainment formula |
| `OQ-07` | PO/PSO combined grade + average-mapping-weight semantics | PO/PSO attainment |
| `OQ-08` | Missing / absent / withheld / exempt / zero denominator policy | Every formula denominator |
| `OQ-09` | Who may change weights/thresholds, and the approval workflow | Policy governance |
| `OQ-10` | Is "Branch" a level separate from "Department"? | Schema, setup APIs |
| `OQ-12` | CIE-II / CIE-III maxima | Assessment templates |

`OQ-06`, `OQ-11`, `OQ-13`…`OQ-27` are also open; see `docs/02` §8.

**Note:** the calculation-policy API (ADR-008) can *store* rules like `CoAverageBlankRule` and
`MarkInclusionRule`, but it deliberately does not decide their default values. That separation is
correct and must be preserved — do not let a policy default quietly become an answer to `OQ-08`.

---

## 8. Documentation drift — action required

`AGENTS.md` §1 and §22 still claim:

> "Documentation and architecture planning only… No build files and no application source code exist yet."

This is **no longer true** and will actively mislead the next contributor or agent. Recommended fix
(a separate, explicit change — not bundled into this report):

- Update §1 current-milestone line to reflect Phase 1 complete / Phase 2 next.
- Replace the §22 repository map with the real tree.
- Record the merged PR and the Phase 1 exit-gate status.
- Add `docs/00` and the ADR list to the reading table in §2.

Until that is done, treat `AGENTS.md` §1/§22 as stale but its **rules** (§4–§21) as fully in force.

---

## 9. Map against the roadmap (`docs/13`)

| Phase | Definition | Actual state |
|---|---|---|
| **0** Decisions & reference data | Signed decisions + golden dataset | ❌ 0 of 27 decisions resolved; workbook missing |
| **1** Foundation | Login, structure, courses, roster, audit | 🟡 **Mostly done** — auth, RBAC, institution, courses, COs, audit ✅ · student master/roster import ❌ · CI ❌ · openapi file ❌ · frontend unmerged |
| **2** Assessments & marks | Configurable assessments, marks grid, imports, lock | ❌ Not started (DB tables only) |
| **3** Calculation engine | Deterministic engine + parity | ❌ Not started |
| **4** Reporting | Reports, dashboards, snapshots | ❌ Not started |
| **5** Survey & PO/PSO | CES + indirect attainment | ❌ Not started |
| **6** Action plans | Gap detection + HOD review | ❌ Not started |
| **7** Hardening & rollout | Security, perf, a11y, pilot | ❌ Not started (some security baseline landed early in Phase 1) |

**Phase 1 exit gate is not yet met** — roster import, CI skeleton and the committed OpenAPI contract are
all named in the Phase 1 scope and none exist.

---

## 10. Recommended next steps

In dependency order:

1. **Obtain and sanitize the workbook** (`reference/`), record its hash, and start the golden dataset. Nothing academic moves without it.
2. **Get `verify -Pintegration` green** against a real PostgreSQL; fix any Flyway `V1`–`V14` breakage. This validates 17 commits of schema work.
3. **Close `OQ-01`, `OQ-02`, `OQ-03`, `OQ-05`, `OQ-08`, `OQ-09`** — the six that gate the engine — via ADRs in `docs/decisions/`.
4. **Finish the Phase 1 tail:** student master + roster import (preview/validate/confirm/rollback), then a minimal CI pipeline (`infra/ci`), then commit `docs/api/openapi.yaml` generated from springdoc.
5. **Rebase `cie-frontend` onto `main`** and wire it to the existing auth/course/policy endpoints — or park it explicitly and start Phase 2 backend first. Decide which; do not leave it 15 commits behind indefinitely.
6. **Write the calculation engine as a pure, DB-free module** with boundary tests (`49.99 / 50 / 59.99 / 60 / 69.99 / 70`, blank, absent, zero-max) — runnable before the workbook arrives, except for parity fixtures.
7. **Correct `AGENTS.md`** (§8 above).

---

## 11. How to verify everything in this report

```powershell
# Commit and branch state
git log --oneline -20
git status

# Test results (214 tests, 0 failures)
cmd /c ".\backend\mvnw.cmd -B test"; Write-Output "EXITCODE=$LASTEXITCODE"

# PostgreSQL-backed integration check (needs a database + DB_PASSWORD)
.\backend\mvnw.cmd -f backend\pom.xml verify -Pintegration

# Migration inventory
Get-ChildItem backend\src\main\resources\db\migration\*.sql

# What is still empty
Get-ChildItem backend\src\main\java\com\cie\attainment -Directory |
  ForEach-Object { "$($_.Name): $((Get-ChildItem $_.FullName -Filter *.java).Count) java files" }

# Missing artefacts
Test-Path reference\official-cie-workbook.xlsx   # expect False
Test-Path docs\api\openapi.yaml                  # expect False
```

Run from the repository root, with `JAVA_HOME` pointed at JDK 21 (see `backend/README.md`).

---

## 12. Summary for the project owner

- **Built and merged:** identity, login, roles, resource scoping, audit, idempotency, error/correlation
  conventions, academic structure, course + CO configuration, calculation-policy versioning, and a
  14-migration PostgreSQL schema. 214 tests pass.
- **Not built:** the entire academic core — assessments, marks, the calculation engine, attainment,
  survey, reports, action plans — plus student roster and any CI.
- **Hard blocker:** the official workbook is still missing and none of the 27 academic questions are answered.
- **Main risk right now:** the repo looks further along than it is. The schema and docs are ahead of the
  code, the frontend sits on an unmerged branch 15 commits behind, and `AGENTS.md` still describes an
  empty project. Correct the last one first so nobody builds on a false premise.
