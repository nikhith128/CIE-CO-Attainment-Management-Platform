# ADR-010 — Forward-only database corrections after the schema audit

> **Status:** Accepted for the database correction pass (project owner approval, 2026-12-07).
> **Date:** 2026-12-07
> **Deciders:** Project owner; database reviewer
> **Requirements:** `NFR-DATA-001`–`004`, `FR-CALC-001`–`004`, `FR-MARKS-001`–`006`
> **Related:** [docs/09](../09-DATABASE-SCHEMA.md) · [ADR-001](ADR-001-member1-provisional-schema.md) · [ADR-008](ADR-008-calculation-policy-versions.md) · [ADR-009](ADR-009-member1-hardening-and-handoff.md)

---

## 1. Context

A read-only audit of Flyway `V1`–`V12` compared the applied schema with `docs/09`, `docs/11`,
`AGENTS.md`, and the Member 1 ADRs. It found one blocker (a missing `calculation_runs` table with
dangling `calculation_run_id` columns), one register of constraint/index defects, and several
documented-but-unimplemented tables.

The project owner approved a database correction pass with these constraints:

1. Work happens on a new branch; `main` is not touched.
2. Applied migrations `V1`–`V12` must not be edited; fixes are forward-only.
3. Unresolved academic values already encoded in `V6`/`V10` stay as-is (`OQ-04/05/07/08/26`);
   they must not be replaced by a different guess.
4. Breaking renames (`user_role` → `user_roles`, scope enums, audit column names) are out of scope
   until a separate decision record reconciles `docs/09` with the provisional schema.

## 2. Decision

Add two forward-only migrations.

### 2.1 `V13__calculation_runs.sql`

Creates the immutable run header defined by `docs/09` §9.2:

- `calculation_runs` with `run_type`, `status`, `is_current`, `input_hash`, `supersedes_run_id`,
  `triggered_by`, `trigger_reason`, `student_count`, error fields, timestamps, and `trace_json`.
- `uq_run_current ON calculation_runs (course_id) WHERE is_current AND status = 'SUCCEEDED'`, so a
  course has at most one current successful run.
- A trigger that forbids deleting a run and freezes a finished run except for its
  status/current/diagnostic columns. Recalculation inserts a new run; it never rewrites history.
- FKs from `student_co_results`, `course_co_attainment`, `po_pso_results`, `action_plans`, and
  `report_snapshots`.

The FKs are added `NOT VALID` because the result tables may already contain run ids written before
the header table existed. They are enforced for all new rows. `docs/09` §9.3/§9.4/§9.6 illustrate
`ON DELETE CASCADE`; V13 uses `ON DELETE RESTRICT` everywhere instead, including `action_plans` and
`report_snapshots`, because runs can never be deleted and deleting one must not remove or anonymise
the evidence it produced.

**Follow-up required:** after any historical result rows are reconciled with real runs, run
`ALTER TABLE ... VALIDATE CONSTRAINT ...` for each FK. This cannot be done automatically without
inventing run metadata for old rows.

### 2.2 `V14__constraint_and_index_corrections.sql`

Corrections that do not require an academic decision:

| Defect | Correction |
|---|---|
| Policy thresholds allowed equal values | `threshold_level_1 < threshold_level_2 < threshold_level_3` |
| Policy allowed `ROUND_HALF_UP`/`TRUNCATE` | New policies require `ROUNDUP`; Java validator enforces the same rule |
| `BEST_OF` group passed with `pick_count IS NULL` | `pick_count IS NOT NULL` for `BEST_OF`, and any non-null count must be ≥ 1 |
| `student_marks` lacked `NOT_ENTERED` | Status CHECK now includes `NOT_ENTERED` with a NULL mark value |
| Import job could complete without starting | `completed_at` requires `started_at` and must be later |
| CES rating accepted 0–10 | `rating_value BETWEEN 0 AND 4`; a trigger validates the rating-scale JSON values |
| `course_co_attainment` unique key included `section_id` | Unique key is now `(calculation_run_id, course_outcome_id)` per `docs/09` §9.4 |
| `po_pso_results` allowed `COMBINED` while `OQ-07` is open | Basis restricted to `DIRECT`/`INDIRECT` (fail-closed, not a guess) |
| Audit CHECK rejected documented actions | Added `MARKS_UPDATED`, `POLICY_ACTIVATED`; `AuditAction` enum updated |
| Revoked grant blocked re-granting | Unique index now excludes `revoked_at IS NOT NULL` |
| Expired-token logout rejected | `expires_at >= revoked_at` |
| Missing indexes from `docs/09` §14 | Added audit/assessment/enrollment/attendance/action-plan/report/survey/FK indexes |
| Marks totals view coerced missing marks to zero | View counts only `mark_status = 'ENTERED'`; `NULL` ranks last, `bool_or` returns `false` |

Constraints that historical rows might already violate are added `NOT VALID`, so upgrading cannot
fail; they reject all new bad rows. Validate them after cleaning old data.

## 3. Deliberately not changed

- **Academic defaults in `V6`/`V10`** (missing-mark rules, summative source, PO/PSO combine rule,
  blank-CO rule, CES Q6 ratings). Owner decision: leave as-is until `OQ-04/05/07/08/26` are approved.
- **`V10` seed idempotency.** `V10` is already applied; editing it would break Flyway checksums.
  Future seed migrations must use `ON CONFLICT DO NOTHING` or `WHERE NOT EXISTS`.
- **Breaking renames and the scope vocabulary** (`user_role` vs `user_roles`, `GLOBAL`/`SECTION` vs
  `INSTITUTION`/`SELF`). These need an approved ADR that supersedes `docs/09` §5.3 or changes the DB.
- **Missing documented tables** (`assessment_templates`, `question_choice_members`,
  `survey_rating_options`, `survey_answers`, `export_jobs`, `notifications`, `branches`). They belong
  to their phases and, for `branches`, remain gated on `OQ-10`.
- **Action-plan/report status vocabulary renames.** Existing code may depend on the current values.

## 4. Consequences

- Results and snapshots can now reference a real, immutable run.
- The most dangerous constraint holes (silent zero, equal thresholds, invalid CES ratings, null
  `BEST_OF` counts, rejected audit actions) are closed.
- `docs/09` remains the design baseline; this ADR records where the implemented schema intentionally
  differs. `docs/16` traceability still maps requirements to `calculation_runs`, which now exists.
- A database upgraded from `V12` keeps all rows. New writes are constrained; old rows may need
  cleanup before `VALIDATE CONSTRAINT`.

## 5. Verification

- `.\mvnw.cmd -B test` — 214 unit/web-slice tests, no database required, including the new
  validator boundary tests and the migration-inventory test.
- `.\mvnw.cmd -B verify -Pintegration` with `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` — applied
  `V1`–`V14` through Flyway on a fresh PostgreSQL 19 cluster and ran
  `PostgresFlywayAndLifecycleIT`. Result: **BUILD SUCCESS**, 214 unit tests + 1 integration test,
  0 failures.
- Direct SQL checks on that cluster confirmed:
  - a second `is_current` successful run for the same course is rejected by `uq_run_current`;
  - editing `input_hash` on a finished run and deleting any run are rejected by
    `protect_finished_run`;
  - superseding a run and inserting a new current run succeeds;
  - equal policy thresholds, `ROUND_HALF_UP`, `BEST_OF` with `NULL` `pick_count`, a survey scale
    value of 5, and an answered rating of 5 are all rejected;
  - `NOT_ENTERED` marks are accepted, and `v_assessment_student_totals` reports `NULL` (not `0`)
    when only absent/not-entered marks exist, then the correct total once marks are entered.
- Manual check on an upgraded database:

  ```sql
  SELECT conname, convalidated FROM pg_constraint
   WHERE conname IN ('fk_scr_run','fk_cca_run','fk_ppr_run','ck_policy_thresholds',
                     'ck_choice_groups_pick','ck_survey_responses_rating','ck_ppr_basis');
  -- convalidated = false means: enforced for new rows, old rows still to be reconciled
  ```
