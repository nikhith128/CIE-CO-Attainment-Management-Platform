# ADR-011 — Provisional Backend Rules & Open Questions Disposition

> **Status:** `[PROVISIONAL]` — Implemented with configurable policy/scheme settings; pending academic workbook reconciliation.
> **Date:** 2026-12-16
> **Deciders:** Project owner (provisional guidance); backend implementation
> **Related:** [docs/02](../02-REQUIREMENTS.md) · [docs/11](../11-CALCULATION-LOGIC.md) · [V18 migration](../../backend/src/main/resources/db/migration/V18__cie_schemes_and_pdf.sql)

---

## 1. Context

`reference/official-cie-workbook.xlsx` (`1BCS302-OOPJ.xlsx`) and formal academic resolutions for
`OQ-01..OQ-27` are not yet supplied. To unblock backend feature completion without hardcoding any
subject or faking workbook parity, all remaining academic parameters were implemented as
configurable, explicitly labeled `[PROVISIONAL]` rules.

Official workbook parity testing (`G2` against real sanitized workbook fixtures) remains **PENDING**
and must not be faked.

---

## 2. Explicit `[PROVISIONAL]` Rules Adopted

| Topic | OQ Ref | Provisional Rule Implemented | Configurability |
|---|---|---|---|
| Data-driven CIE schemes | `OQ-12/19` | `course_assessment_schemes` table + API (`/api/course-assessment-schemes`); zero hardcoded subjects | Add/edit any `course_type` without code edits |
| Theory CIE scheme | — | `HALF_UP(avg(CIE_I, CIE_II), scale=0)` (25) + A1 (10) + A2 (10) + A3 (5) = 50 | `course_assessment_schemes` (`THEORY`) |
| Integrated CIE scheme | — | `HALF_UP(avg(CIE_I, CIE_II), scale=0)` (25, min 10) + Lab (25, min 10) = 50 (min total 20) | `course_assessment_schemes` (`INTEGRATED`) |
| Test average rounding | — | `RoundingMode.HALF_UP` (`scale=0`) on CIE test averages; CO/PO attainment keeps `RoundingMode.UP` | Per-component `roundingMode` & `scale` |
| Improvement test replacement | — | `IMPROVEMENT` replaces `CIE_I` only when `Improvement > CIE_I` (`MAX_IF_HIGHER`) | `improvementReplacements` in scheme JSON |
| CES rating inclusion | `OQ-04` | `ALL_RATINGS` (`0–4`) included via weighted rating mean | `calculation_policy_versions.parameters.survey_q6_rule` |
| CES per-CO aggregation | `OQ-06` | Simple `MEAN` across included rating questions | `calculation_policy_versions.parameters.survey_co_aggregation` |
| CES min response rate | `OQ-25` | `50%` minimum response rate required before indirect attainment applies | `calculation_policy_versions.parameters.min_survey_response_rate_pct` |
| PO/PSO mapping average | `OQ-07/20` | Average only mapped COs with `strength > 0`; `DIRECT` & `INDIRECT` strictly separated (no combined grade) | `po_pso_results.basis` (`DIRECT`/`INDIRECT`) |
| SEE / Summative source | `OQ-05/13` | Course-wide `SEE`, max `50` marks | `calculation_policy_versions.summative_source` |
| Absent / Exempt / Withheld | `OQ-08` | `ABSENT` = `COUNT_AS_ZERO`; `EXEMPT`, `WITHHELD`, `NOT_ENTERED` = `EXCLUDE_FROM_DENOMINATOR` | Policy `*_mark_rule` columns + V18 default |
| Blank CO rows | `OQ-26` | Skip blank CO rows (`EXCLUDE_BLANK`) in CO and PO/PSO averages | `calculation_policy_versions.co_average_blank_rule` |
| Attendance impact | `OQ-27` | Attendance does not affect attainment (tracked for reporting context only) | Calculation engine policy |
| Student self-report | `OQ-11` | Implemented (`GET /api/students/{studentId}/courses/{courseId}/report`), **disabled by default** | `app.features.student-self-report-enabled: false` |
| Report export approval gate | `OQ-14` | Report exports require an `APPROVED` snapshot (`409 Conflict` otherwise); raw marks exports stay open | `app.features.require-report-approval-for-export: true` |
| PDF engine | `BD-06` | Apache PDFBox `3.0.3` in `ReportExporter` | `ExportFormat.PDF` |

---

## 3. Simplest `[PROVISIONAL]` Options Chosen for Unlisted Open Questions

1. **Co-teaching (`OQ-21`):** Multiple `COURSE_FACULTY` assignments on the same course are permitted; server authorization grants course-scoped access if a user holds an active grant for the course/section (`AuthorizationService.requireCourse`). `[PROVISIONAL]`
2. **HOD marks editing (`OQ-22`):** HOD role (`HOD_REVIEWER`) has read/review/approve/unlock permissions; direct student marks entry stays with `COURSE_FACULTY` (`marks:write`). `[PROVISIONAL]`
3. **USN & cohort reconciliation (`OQ-01`, `OQ-02`, `OQ-16`):** Enrollment-based roster scoped by institution/offering (`enrollments` + unique normalized `usn` per institution); `#REF!` / broken formulas from legacy sheets are rejected at import time rather than guessed. `[PROVISIONAL]`
4. **CO count (`OQ-03`):** Configurable per course via `courses.expected_co_count` (arbitrary count, default 5). `[PROVISIONAL]`
5. **Organizational "Branch" vs "Department" (`OQ-10`):** Treated as `departments` without introducing a separate Branch table unless future institutional hierarchy requires it. `[PROVISIONAL]`
6. **Student survey submission & anonymity (`OQ-15`):** `SurveyAnonymityMode.ANONYMOUS` suppresses individual response rows (`survey_responses.student_id = NULL`) while enforcing single submission via `survey_respondents`. `[PROVISIONAL]`
7. **Autosave / Attendance capture (`OQ-23`, `OQ-24`):** Explicit save (`PUT /api/assessments/{id}/marks`) + aggregate course-level `attendance` records (`classes_attended / classes_conducted`) as structured in `V5`. `[PROVISIONAL]`
8. **SSO & Hosting (`OQ-17`, `OQ-18`):** Email/JWT local auth with password lockout + Docker Compose (`infra/docker/docker-compose.yml`) and GitHub Actions CI (`infra/ci/backend.yml`). `[PROVISIONAL]`
