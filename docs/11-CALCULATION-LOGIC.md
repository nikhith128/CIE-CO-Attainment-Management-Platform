# 11 — Calculation Logic

> **Document ID:** DOC-11 (mandatory reading for any calculation change)
> **Status:** Baseline v1.0 — 2026-12-06. Formulas below are transcribed from the official specification §11–§17 and marked by confidence. Values from the workbook are **observed**, not yet academically approved.
> **Sources:** Official specification §11–§18, §20; workbook audit facts; `AGENTS.md` §11.
> **Related:** [02 Requirements](02-REQUIREMENTS.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [12 Testing](12-TESTING-STRATEGY.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)
> **Parity target:** the official workbook `1BCS302-OOPJ.xlsx` — **currently missing** (`reference/README.md`).

---

## 1. Reading Rules

1. **Do not "simplify" a formula** because two weights happen to be equal. Keep the referenced roles explicit (e.g., `AT3` direct weight, `AT4` indirect weight) even when both are 50.
2. **Do not replace `ROUNDUP`** with `HALF_UP`, `CEILING`, or display rounding.
3. **Do not choose a missing-data denominator.** It is `[PENDING OQ-08]`.
4. Every computed value must be reproducible from stored inputs + a versioned policy.
5. Every run stores an immutable trace. A recalculation is a new run.
6. All arithmetic uses `BigDecimal`; no `double`/`float`.
7. A value marked `[PENDING]` must not be hard-coded. Leave the branch unimplemented or fail closed.

### Status legend

| Label | Meaning here |
|---|---|
| `[CONFIRMED — SPEC]` | Formula/behaviour explicitly described in the specification. |
| `[OBSERVED — WORKBOOK]` | Described from workbook inspection in the spec, but not independently verified against the file (missing). |
| `[PENDING]` | Requires an academic decision before implementation. |
| `[PROPOSED]` | Implementation guidance from this documentation set. |

---

## 2. Policy Values

All values are **configuration**, not constants. They belong to `calculation_policy_versions` (see `09` §9.1).

| Symbol | Meaning | Observed workbook value | Status |
|---|---|---|---|
| `AT1` | Formative weight | 50 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `AT2` | Summative weight | 50 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `AT3` | Direct weight | 90 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `AT4` | Indirect weight | 10 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `T5` | Target student score (%) | 60 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `AX1` | Level-1 threshold | 50 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `AX2` | Level-2 threshold | 60 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| `AX3` | Level-3 threshold | 70 | `[OBSERVED — WORKBOOK]`, `[PENDING APPROVAL]` |
| Scale | Result decimal places | 2 | `[OBSERVED — WORKBOOK]` |
| Mode | Rounding | `ROUNDUP` (away from zero) | `[CONFIRMED — SPEC]` |

**Validation constraints**

- `0 ≤ AT1, AT2, AT3, AT4, T5, AX1, AX2, AX3 ≤ 100`.
- `AX1 < AX2 < AX3` (spec requires ordered thresholds).
- `AT1 + AT2 = 100` and `AT3 + AT4 = 100` **if** the approved policy uses percentage weights (spec §18: "weights sum to 100 where applicable"); confirm before enforcing.
- Changing any value creates a new policy version, requires authorization, triggers an impact preview, and recalculates affected courses.

> **Do not seed these values as `ACTIVE`.** Seed as `DRAFT` until approved (OQ-09).

---

## 3. Rounding Semantics

Excel `ROUNDUP(x, 2)` rounds **away from zero** to 2 decimals. For non-negative academic values this equals "ceiling at 2 decimals".

```java
// Correct
BigDecimal rounded = value.setScale(2, RoundingMode.UP);

// Wrong — changes results at boundaries
BigDecimal wrong = value.setScale(2, RoundingMode.HALF_UP);
```

| Input | `ROUNDUP(_,2)` | `HALF_UP(_,2)` |
|---|---|---|
| `49.994` | `50.00` | `49.99` |
| `59.999` | `60.00` | `60.00` |
| `1.234` | `1.24` | `1.23` |
| `2.100` | `2.10` | `2.10` |

**Rules**

- Round only at the points the formula specifies. Do not round intermediates that the formula keeps unrounded.
- Store results at scale 2 with `RoundingMode.UP` where specified.
- Percentages that feed threshold comparisons use the **same value the formula compares**, not a re-rounded display value.
- Display formatting (e.g., hiding trailing zeros) must not alter stored values.
- `BigDecimal.equals` compares scale; compare numerically with `compareTo` in tests.

---

## 4. Calculation Pipeline

Per spec §20.

```mermaid
flowchart TD
    A["Validate configuration + data"] --> B["Compute assessment totals"]
    B --> C["Compute attendance"]
    C --> D["Compute student CO earned / max / %"]
    D --> E["Compute formative attainment per CO"]
    E --> F["Compute summative attainment per CO"]
    F --> G["Compute direct CO attainment"]
    G --> H["Survey statistics → indirect attainment"]
    H --> I["Compute final CO attainment"]
    I --> J["Compute PO/PSO direct + indirect"]
    J --> K["Averages / summary"]
    K --> L["Persist run + trace"]
    L --> M["Generate report snapshot"]
```

**Fail-closed validation before computing**

- Assessment structure valid; question maxima > 0; bundles valid.
- Every assessed question mapped to a CO (or explicitly flagged).
- Roster reconciled; no duplicate/unknown students.
- Attendance `0 ≤ attended ≤ conducted`.
- Policy weights/thresholds valid and `ACTIVE`.
- Survey window closed or responses frozen for indirect calculation.
- Missing/absent/withheld/exempt policy resolved (OQ-08); otherwise abort with `CALCULATION_POLICY_INVALID`.

---

## 5. Assessment Totals (CIE-I / II / III)

### 5.1 CIE-I — `[CONFIRMED — SPEC §11]`

Four three-part options in two best-of groups. For student row `r`:

```text
CIE_I(r) = SUM(
             MAX(SUM(D:F), SUM(G:I)),     -- group 1 winner
             MAX(SUM(J:L), SUM(M:O))      -- group 2 winner
           )
```

Literal row-10 example:

```excel
=SUM(MAX(SUM(D10:F10),SUM(G10:I10)),MAX(SUM(J10:L10),SUM(M10:O10)))
```

### 5.2 CIE-II — `[CONFIRMED — SPEC §11]`

```text
CIE_II(r) = SUM(
              MAX(SUM(D:E), SUM(G:H)),    -- group 1 winner
              MAX(SUM(J:K), SUM(M:O))     -- group 2 winner
            )
```

Literal row-10 example:

```excel
=SUM(MAX(SUM(D10:E10),SUM(G10:H10)),MAX(SUM(J10:K10),SUM(M10:O10)))
```

### 5.3 CIE-III — `[CONFIRMED — SPEC §11]`

```text
CIE_III(r) = SUM(
               MAX(SUM(D:E), SUM(F:G)),   -- group 1 winner
               MAX(SUM(H:I), SUM(J:K))    -- group 2 winner
             )
```

Literal row-9 example:

```excel
=SUM(MAX(SUM(D9:E9),SUM(F9:G9)),MAX(SUM(H9:I9),SUM(J9:K9)))
```

### 5.4 Generalisation (proposed engine model)

The literal ranges are **template-specific**, not universal (spec §10). The engine should evaluate a configured structure:

- A **choice group** contains two or more **option bundles**.
- An option bundle is a set of questions.
- A group's contribution is the maximum bundle sum for `BEST_OF`, or the configured rule (`MANDATORY`, `ALL`, `CUSTOM`).
- The assessment total is the sum of group contributions.

```text
groupContribution(group) =
    BEST_OF   → max over bundles ( sum(bundle marks) )
    MANDATORY → sum(required bundle marks)
    ALL       → sum(all bundle marks)
    CUSTOM    → sum(top N bundle sums)

assessmentTotal = Σ groupContribution(group)
```

**Worked example — CIE-I**

| Group | Bundle A | Bundle B | Winner |
|---|---|---|---|
| G1 | `D:F = 8+7+6 = 21` | `G:I = 9+6+8 = 23` | 23 |
| G2 | `J:L = 7+8+5 = 20` | `M:O = 10+9+8 = 27` | 27 |

```text
CIE_I = 23 + 27 = 50
```

**Edge cases**

- A mark cell is `ABSENT`/`WITHHELD`/`EXEMPT` → treated per OQ-08, not silently `0`.
- Empty bundle → sum is 0 only if the approved policy says so; otherwise flag incomplete data.
- A bundle with a missing question mapping → validation error, not a partial total.
- Total above the displayed maximum is allowed only if the template permits it; otherwise flag.

---

## 6. Attendance

### 6.1 Formula — `[CONFIRMED — SPEC §11]`

```text
attendancePercent = attended / conducted * 100
```

Observed sheet-specific cells: CIE-I `=Q10/$R$5*100`; CIE-II `=Q10/$S$5*100`; CIE-III `=M9/$N$6*100`. These locations differ per sheet and must be normalised, not copied.

### 6.2 Storage and guards

- Store `classesConducted` and `classesAttended`; **derive** the percentage.
- `conducted == 0` → percentage `null` (not `0`, not division error).
- `attended > conducted` → validation error `ATTENDANCE_INVALID`.
- Negative values → validation error.
- Percentage is displayed at 2 decimals but stored/computed with documented scale; it does **not** feed CIE totals unless a configured policy says attendance is an assessment component.
- Whether attendance contributes to attainment is `[PENDING]`; the workbook uses it as context/report data.

**Worked example:** `36 / 40 * 100 = 90.00`.

---

## 7. Student CO Earned, Maximum, and Percentage

### 7.1 CO aggregation — `[OBSERVED — WORKBOOK, spec §12]`

For student row `r` and CO number `n` (`1`…`6`):

```text
earned_CO(n, r) = SUMIF(CO_row, n, marks_row(r))

max_CO(n, r) = SUMIFS(
                  max_marks_row,
                  CO_row, n,
                  marks_row(r), ">" & -1
               )
```

- `CO_row` is the row of CO identifiers (D7:AT7); `marks_row` is the student's marks; `max_marks_row` is the per-question maximum.
- The `> -1` condition includes zero and any numeric mark, and excludes blanks/text.
- **The intended missing-mark rule is `[PENDING OQ-08]`.** Replicate the observed behaviour only behind an approved policy switch; do not assume blanks are excluded forever.

### 7.2 CO percentage — `[CONFIRMED — SPEC §12]`

```text
CO_percent(n, r) =
    IF max_CO(n, r) > 0
       THEN ROUNDUP( earned_CO(n, r) / max_CO(n, r) * 100, 2 )
       ELSE null        -- Excel: IF(AW13, AV13/AW13%, 0) guard
```

- The denominator guard is mandatory: denominator 0 → `null`/guarded value, never `NaN`.
- Store earned, maximum, percentage, mapped question count, and a trace.

**Worked example**

| Question | Max | Mark | CO |
|---|---|---|---|
| 1a | 5 | 4 | CO1 |
| 1b | 5 | 5 | CO1 |
| 2a | 5 | 3 | CO1 |
| 3a | 5 | 0 | CO1 |

```text
earned_CO1 = 4 + 5 + 3 + 0 = 12
max_CO1    = 5 + 5 + 5 + 5 = 20      (all marks numeric, including 0)
CO1%       = ROUNDUP(12 / 20 * 100, 2) = 60.00
```

If one CO1 question is blank and the approved policy excludes blanks, the denominator would be 15 instead of 20. That choice is exactly what OQ-08 must decide; both outcomes must be testable.

---

## 8. Formative Attainment

### 8.1 Definition — `[OBSERVED — WORKBOOK, spec §13]`

For each CO:

```text
eligibleStudents(CO) = students with a non-zero CO maximum/eligible denominator
atOrAboveTarget(CO)  = students whose CO_percent ≥ T5

formativePercent(CO) = IFERROR( atOrAboveTarget / eligibleStudents * 100, 0 )
```

- The target is the **student score** `T5` (observed 60), not the level threshold.
- The workbook uses `COUNTIF`/`COUNT` over the CO percent range.
- Students with missing/absent marks are included or excluded according to OQ-08; the denominator is not silently coerced.

### 8.2 Formative level — `[CONFIRMED — SPEC §13]`

```text
level(p) =
    p < AX1            → 0
    AX1 ≤ p < AX2      → 1
    AX2 ≤ p < AX3      → 2
    p ≥ AX3            → 3
```

With observed thresholds: `<50 → 0`, `[50,60) → 1`, `[60,70) → 2`, `≥70 → 3`.

**Worked example:** 20 eligible students, 13 at or above 60%.

```text
formativePercent = 13 / 20 * 100 = 65.00
formativeLevel   = 2          (60 ≤ 65 < 70)
```

**Boundary examples**

| Percent | Level |
|---|---|
| 49.99 | 0 |
| 50.00 | 1 |
| 59.99 | 1 |
| 60.00 | 2 |
| 69.99 | 2 |
| 70.00 | 3 |

---

## 9. Summative Attainment

### 9.1 Source — `[PENDING OQ-05]`

The inspected workbook uses the **CIE-I SEE score column `S`**, with maximum marks from the IA summative setting (50), so the target is:

```text
summativeTargetMarks = T5 / 100 * summativeMaxMarks
                     = 60 / 100 * 50 = 30
```

> The summative source and maximum are **not** confirmed as a universal rule. The engine must read `summativeSource` and `summativeMaxMarks` from policy. Do not assume "CIE-I SEE, max 50" for every course.

### 9.2 Formula — `[OBSERVED — WORKBOOK, spec §13]`

```text
summativePercent = IFERROR(
    COUNT(SEE_score ≥ summativeTargetMarks) / COUNT(numeric SEE scores) * 100,
    0
)

summativeLevel = level(summativePercent)      -- same 50/60/70 thresholds
```

**Worked example:** 20 numeric SEE scores, 11 ≥ 30.

```text
summativePercent = 11 / 20 * 100 = 55.00
summativeLevel   = 1          (50 ≤ 55 < 60)
```

### 9.3 CO-level summative

The CO Attainment report applies the **same summative attainment level** to every CO where CO data is valid, while formative is CO-specific. This observed behaviour must be preserved unless a policy decision changes it.

**Edge cases:** no numeric scores → `0` (guarded) and a warning; scores above max → validation error; absent/withheld → OQ-08.

---

## 10. Direct CO Attainment

### 10.1 Formula — `[CONFIRMED — SPEC §13/§15]`

```text
directCO(CO) = (AT2 / 100) * summativeLevel(CO)
             + (AT1 / 100) * formativeLevel(CO)
```

With observed 50/50:

```text
directCO = 0.50 * summativeLevel + 0.50 * formativeLevel
```

- Inputs are **levels 0–3**, not raw percentages.
- Weights are applied as percentages (`AT2%`, `AT1%`).
- No rounding is applied at this step unless the approved policy says so; store at a documented scale.

**Worked example:** formative level 2, summative level 1.

```text
directCO = 0.50 * 1 + 0.50 * 2 = 1.50
```

---

## 11. Indirect CO Attainment (CES)

### 11.1 Survey question percentage — `[OBSERVED — WORKBOOK, spec §14]`

For Q1–Q5:

```text
questionPercent = IFERROR(SUM(ratingCounts) / respondentCount * 100, 0)
```

This sums the counts of all five rating categories (0–4) and divides by the number of students.

**Q6 anomaly — `[PENDING OQ-04]`:** the observed `G8` formula is:

```excel
=IFERROR((SUM(G12:G14)/B7)*100,0)
```

It excludes rating rows 10 and 11 (categories 0 and 1). This may be intentional "positive-rating only" logic or an error. **Do not implement either interpretation until approved.** The data model stores `aggregation_rule` (`ALL_RATINGS | POSITIVE_ONLY | CUSTOM`).

### 11.2 Survey level

```text
indirectLevel(question) = level(questionPercent)   -- same 50/60/70 thresholds
```

### 11.3 Mapping CES questions to COs — `[PENDING OQ-06]`

The spec does not confirm how each CES question maps to a CO. Options include one-to-one, weighted, or all-question average. The engine must read an approved mapping; until then, indirect CO attainment cannot be finalised.

```text
indirectCO(CO) = aggregate( indirectLevel(q) for q mapped to CO )
```

The aggregation function (mean, weighted mean, max) is `[PENDING OQ-06]`.

**Worked example (illustrative only):** if CO1 maps to Q1–Q2 and their levels are 2 and 3, a simple mean gives `2.5`; a weighted policy could differ. This example must not be treated as approved.

---

## 12. Final CO Attainment

### 12.1 Formula — `[CONFIRMED — SPEC §15]`

```text
finalCO = IFERROR(
             ROUNDUP( (AT3 / 100) * directCO
                    + (AT4 / 100) * indirectCO,
                    2 ),
             null
          )
```

With observed values:

```text
finalCO = ROUNDUP(0.90 * directCO + 0.10 * indirectCO, 2)
```

**Worked example**

```text
directCO   = 1.50
indirectCO = 2.10

raw   = 0.90 * 1.50 + 0.10 * 2.10 = 1.35 + 0.21 = 1.56
finalCO = ROUNDUP(1.56, 2) = 1.56
```

A raw value of `1.561` would yield `1.57`; `1.5601` also `1.57`.

### 12.2 Average row — `[OBSERVED — WORKBOOK, spec §15]`

```text
average(column) = ROUNDUP( AVERAGE(valid CO values), 2 )
```

The workbook computes this for formative, summative, direct, indirect, and final. Excel `AVERAGE` ignores text/blank cells. **Document whether blank COs are excluded**, and keep the rule explicit in the report query. Do not let a presentation average silently change the underlying CO rows.

---

## 13. PO / PSO Attainment

### 13.1 Mapping matrix — `[CONFIRMED — SPEC §16]`

- PO1–PO12 and PSO1–PSO3; mapping strengths typically `0–3`.
- `0` means no contribution; blank is treated per approved policy (do not silently equal 0 unless decided).
- The matrix is editable and versioned; edits invalidate results.

### 13.2 Contribution — `[CONFIRMED — SPEC §16]`

For each CO mapped to an outcome:

```text
contribution(CO, outcome) =
    ROUNDUP( coAttainmentGrade(CO) * strength(CO, outcome) / 3, 2 )
```

- `coAttainmentGrade` is the direct or indirect CO value for the corresponding section (direct section uses direct CO; indirect section uses indirect CO).
- Division by 3 reflects the 0–3 strength scale.

### 13.3 Weighted sum, maximum weight, percent — `[CONFIRMED — SPEC §16]`

```text
weightedSum(outcome) = Σ contribution(CO, outcome)
maxWeight(outcome)   = Σ strength(CO, outcome)          -- over mapped COs

poPercent(outcome) = IFERROR( weightedSum / maxWeight * 100, 0 )
```

### 13.4 Grade — `[CONFIRMED — SPEC §16]`

```text
averageMappingWeight = average strength over the mapped COs   -- exact semantics PENDING OQ-07

poGrade(outcome) = ROUNDUP( poPercent * averageMappingWeight / 100, 2 )
```

**Direct and indirect sections are computed separately**, as the workbook does. A **combined final PO/PSO grade is not confirmed** (`[PENDING OQ-07]`); `po_pso_results.combined_grade` stays null unless approved.

**Worked example (illustrative)**

| CO | Direct grade | Strength to PO2 | Contribution `ROUNDUP(g × s / 3, 2)` |
|---|---|---|---|
| CO1 | 2.10 | 3 | `ROUNDUP(2.10, 2) = 2.10` |
| CO2 | 1.50 | 2 | `ROUNDUP(1.00, 2) = 1.00` |
| CO3 | 2.40 | 1 | `ROUNDUP(0.80, 2) = 0.80` |

```text
weightedSum  = 2.10 + 1.00 + 0.80 = 3.90
maxWeight    = 3 + 2 + 1 = 6
poPercent    = 3.90 / 6 * 100 = 65.00
avgWeight    = 6 / 3 = 2.00
poGrade      = ROUNDUP(65.00 * 2.00 / 100, 2) = 1.30
```

**Edge cases**

- `maxWeight = 0` (no mapping) → percent `0` guarded, grade `0`, flag "no mapping".
- Strength outside `0–3` → validation error.
- Duplicate mapping for the same CO/outcome → validation error.
- A CO with no attainment value → excluded or treated per policy; record it in the trace.

---

## 14. Calculation Trace

Every result must be explainable. A trace is stored per result row (`trace_json`) and summarised at run level.

**Minimum trace fields**

| Field | Example |
|---|---|
| `policyVersionId` / `versionLabel` | `pol-4` / `2026-27-v1` |
| `formulaId` | `CO_PERCENT_V1` |
| `inputs` | earned `12`, max `20`, mapped questions `4` |
| `denominator` | `20` and how it was derived |
| `numerator` | `13` students at/above target |
| `thresholds` | `T5=60`, `AX1=50`, `AX2=60`, `AX3=70` |
| `weights` | `AT1=50`, `AT2=50`, `AT3=90`, `AT4=10` |
| `rounding` | `UP`, scale `2` |
| `intermediate` | `0.90*1.50 + 0.10*2.10 = 1.56` |
| `result` | `1.56` |
| `excludedStudents` | list/count with reason (absent/withheld/exempt/no marks) |

```json
{
  "formulaId": "FINAL_CO_V1",
  "policyVersion": "2026-27-v1",
  "inputs": { "directCO": 1.50, "indirectCO": 2.10, "AT3": 90, "AT4": 10 },
  "intermediate": "0.90*1.50 + 0.10*2.10 = 1.56",
  "rounding": { "mode": "UP", "scale": 2 },
  "result": 1.56
}
```

**Drill-down requirement:** faculty must be able to navigate from an attainment value → contributing COs → students → questions → marks (spec §12, §20). The API exposes this at `/api/courses/{courseId}/co-attainment/{coId}/drilldown`.

---

## 15. Recalculation and Staleness

**Triggers (spec §20):**

- Marks edit
- Question max marks change
- Question/CO mapping edit
- Assessment structure change
- Enrollment change
- Survey response change (or survey close)
- Threshold/weight change
- Approved configuration/policy version change

**Rules**

- Any trigger marks existing results `STALE`; it does **not** mutate them.
- Recalculation creates a new run with a new `inputHash` and `supersedesRunId`.
- Only one `is_current` successful run per course.
- The UI and reports show the last successful run's timestamp and policy version, plus a stale warning when applicable.
- A policy change requires an impact preview and recalculation of affected courses (spec §18).

```mermaid
stateDiagram-v2
    [*] --> QUEUED
    QUEUED --> RUNNING
    RUNNING --> SUCCEEDED
    RUNNING --> FAILED
    SUCCEEDED --> STALE: input/policy changed
    STALE --> QUEUED: recalculation
    SUCCEEDED --> SUPERSEDED: newer successful run
    FAILED --> QUEUED: retry
```

---

## 16. Worked End-to-End Example (Illustrative)

> Numbers are constructed for explanation only and are **not** approved expected outputs.

**Inputs:** 20 eligible students; CO1; formative 13/20 at/above target; summative 11/20 at/above target; CES indirect level 3.

```text
CO1 student percentages  → 13 students ≥ 60
formativePercent = 13/20*100 = 65.00      → level 2
summativePercent = 11/20*100 = 55.00      → level 1
directCO  = 0.50*1 + 0.50*2 = 1.50
indirect  = 3 (from approved CES mapping)
finalCO   = ROUNDUP(0.90*1.50 + 0.10*3, 2)
          = ROUNDUP(1.35 + 0.30, 2)
          = ROUNDUP(1.65, 2)
          = 1.65
```

If the final raw value were `1.651`, the result would be `1.66` (round up), not `1.65`.

---

## 17. Mandatory Boundary Tests

| Case | Expected behaviour |
|---|---|
| Percent `49.99` | level 0 |
| Percent `50.00` | level 1 |
| Percent `59.99` | level 1 |
| Percent `60.00` | level 2 |
| Percent `69.99` | level 2 |
| Percent `70.00` | level 3 |
| Target student score `59.99` vs `60` | Below/at target changes numerator |
| Final raw `x.xx4` / `x.xx5` | `ROUNDUP` away from zero; assert exact |
| Empty marks | Guarded; per OQ-08, never `NaN` |
| Zero maximum | Percentage guarded (`null`/0), level handled |
| Absent / withheld / exempt | Distinct handling per OQ-08 |
| All students at/above | Level 3, denominator correct |
| No eligible students | Guarded `0`/`null` + warning |
| Attendance conducted `0` | Percentage `null`, no error |
| Attendance attended > conducted | Validation error |
| PO max weight `0` | Percent/grade guarded, "no mapping" flag |
| Mapping strength `0,1,2,3` | Contribution correct; 0 contributes nothing |
| Q6 positive-only vs all-ratings | Must be switchable; blocked by OQ-04 |
| Policy weights not 100 | Rejected with `POLICY_WEIGHTS_INVALID` |
| Thresholds unordered | Rejected with `POLICY_THRESHOLDS_UNORDERED` |
| Same inputs + policy re-run | Identical output and hash |

Full test design: [12 — Testing Strategy](12-TESTING-STRATEGY.md).

---

## 18. Formula Identifier Registry (Proposed)

Stable IDs let traces, tests, and reports reference a formula without ambiguity.

| ID | Formula | Status |
|---|---|---|
| `CIE_TOTAL_BESTOF_V1` | Configurable best-of group totals | `[PROPOSED]` |
| `ATTENDANCE_PERCENT_V1` | `attended/conducted*100` | `[CONFIRMED — SPEC]` |
| `STUDENT_CO_PERCENT_V1` | `ROUNDUP(earned/max*100,2)` with guard | `[CONFIRMED — SPEC]` |
| `FORMATIVE_PERCENT_V1` | at/above target ÷ eligible × 100 | `[OBSERVED — WORKBOOK]` |
| `LEVEL_THRESHOLD_V1` | 50/60/70 → 0–3 | `[CONFIRMED — SPEC]` |
| `SUMMATIVE_PERCENT_V1` | at/above target marks ÷ numeric scores × 100 | `[PENDING OQ-05]` |
| `DIRECT_CO_V1` | `AT2%*summativeLevel + AT1%*formativeLevel` | `[CONFIRMED — SPEC]` |
| `CES_QUESTION_PERCENT_V1` | rating counts ÷ respondents × 100 | `[OBSERVED — WORKBOOK]` |
| `CES_Q6_V1` | positive-only variant | `[PENDING OQ-04]` |
| `INDIRECT_CO_V1` | CES question aggregation | `[PENDING OQ-06]` |
| `FINAL_CO_V1` | `ROUNDUP(AT3%*direct + AT4%*indirect,2)` | `[CONFIRMED — SPEC]` |
| `PO_CONTRIBUTION_V1` | `ROUNDUP(COgrade*strength/3,2)` | `[CONFIRMED — SPEC]` |
| `PO_PERCENT_V1` | `weightedSum/maxWeight*100` | `[CONFIRMED — SPEC]` |
| `PO_GRADE_V1` | `ROUNDUP(percent*avgWeight/100,2)` | `[CONFIRMED — SPEC]` |
| `PO_COMBINED_V1` | direct+indirect combined grade | `[PENDING OQ-07]` |
| `AVERAGE_ROW_V1` | `ROUNDUP(AVERAGE(valid),2)` | `[OBSERVED — WORKBOOK]` |

---

## 19. Implementation Contract (Proposed)

```java
public record CalculationInput(
    UUID courseId,
    List<AssessmentInput> assessments,
    List<StudentInput> students,
    List<CoMapping> coMappings,
    List<PoPsoMapping> poPsoMappings,
    List<SurveyInput> surveys,
    AttendanceInput attendance
) {}

public record CalculationPolicy(
    UUID policyVersionId,
    String versionLabel,
    BigDecimal at1, BigDecimal at2, BigDecimal at3, BigDecimal at4,
    BigDecimal targetStudentScore,
    BigDecimal ax1, BigDecimal ax2, BigDecimal ax3,
    int scale,
    RoundingMode roundingMode,
    SummativeSource summativeSource,
    BigDecimal summativeMaxMarks,
    AggregationRule q6Rule,
    CoSurveyMapping coSurveyMapping
) {}

public record CalculationResult(
    List<StudentCoResult> studentCoResults,
    List<CourseCoAttainment> coAttainment,
    List<PoPsoResult> poPsoResults,
    CalculationTrace trace
) {}

public interface CalculationEngine {
    CalculationResult calculate(CalculationInput input, CalculationPolicy policy);
}
```

**Constraints**

- No Spring, web, JPA, or POI imports in the calculation package.
- No global/static mutable state.
- Policy and inputs are immutable records.
- Every branch is unit-tested without a database.
- The engine throws typed `CalculationException` with a stable code; it never returns a partial result silently.

---

## 20. Open Calculation Questions

| ID | Question | Blocks | Owner |
|---|---|---|---|
| OQ-03 | CO1–CO5 or CO1–CO6? Which COs count in averages? | Student CO, averages | Academic owner |
| OQ-04 | CES Q6: positive-only (rows 12–14) or all ratings? | Indirect CO | Academic owner |
| OQ-05 | Summative source: CIE-I SEE `S`, max 50, target 60% — universal? | Summative | Academic owner |
| OQ-06 | How CES questions map to COs; aggregation function? | Indirect CO, final CO | Academic owner |
| OQ-07 | PO/PSO combined grade and average-mapping-weight semantics? | PO/PSO final | Academic owner |
| OQ-09 | Who approves policy changes; effective-date rules? | Policy activation | Institution |
| OQ-08 | Missing/absent/withheld/exempt/zero denominator policy? | Every percentage | Academic owner |
| OQ-01/02 | Roster reconciliation; 106 `#REF!` cells in IA rows 202, 205–209 | Parity validation | Institution |
| OQ-26 | Should blank COs be excluded from the average row? | Averages | Academic owner |
| OQ-27 | Does attendance contribute to attainment or only reporting? | CIE totals | Academic owner |

Full register: [02 — Requirements](02-REQUIREMENTS.md) §8.

---

## Appendix A — Excel-to-Engine Mapping

| Workbook artefact | Engine representation | Status |
|---|---|---|
| CIE-I/II/III columns and bundles | `assessment_questions` + `question_choice_groups` + members | `[PROPOSED]` |
| `S` SEE score | Summative assessment component | `[PENDING OQ-05]` |
| IA CO row `D7:AT7` | `question_co_mapping` | `[CONFIRMED — SPEC]` |
| IA earned/max/percent columns | `student_co_results` | `[CONFIRMED — SPEC]` |
| IA `AT1–AT4`, `T5`, `AX1–AX3` | `calculation_policy_versions` | `[OBSERVED — WORKBOOK]` |
| CO Attainment rows | `course_co_attainment` | `[CONFIRMED — SPEC]` |
| PO ATTAINMENT matrix | `co_po_mappings` | `[CONFIRMED — SPEC]` |
| PO direct/indirect sections | `po_pso_results` | `[CONFIRMED — SPEC]` |
| CES Q1–Q6 | `survey_questions` / `survey_answers` | `[CONFIRMED — SPEC]` |
| Action Plan table | `action_plans` / `action_plan_actions` | `[CONFIRMED — SPEC]` |

## Appendix B — Workbook Parity Checklist (blocked until file supplied)

- [ ] Confirm 12,973 formulas and reproduce totals for a sample of students.
- [ ] Resolve 106 `#REF!` cells in `IA` rows 202 and 205–209.
- [ ] Reconcile rosters: CIE-I 186, CIE-II 221, CIE-III 200; CIE-I∩CIE-II = 186; CIE-II has 35 extra; CIE-III mismatch.
- [ ] Confirm Q6 formula interpretation and denominator.
- [ ] Confirm summative source/max/target.
- [ ] Confirm PO/PSO combined-grade expectation.
- [ ] Confirm average-row blank handling.
- [ ] Capture workbook version/hash and sanitize student data before storing fixtures.

> Until this checklist is complete, formulas are `[OBSERVED]`/`[PENDING]`, not parity-verified.

## Appendix C — Status Labels

Use exactly: `[CONFIRMED]`, `[PROPOSED]`, `[PENDING]`, `[OPTIONAL]`. See `AGENTS.md` §4.

## Appendix D — Decision Record Template

Create as `docs/decisions/ADR-<NNN>-<slug>.md`.

```markdown
# ADR-<NNN> — <Title>

- **Status:** PROPOSED | APPROVED | REJECTED | SUPERSEDED
- **Date:** YYYY-MM-DD
- **Owners:** <academic/technical owner>
- **Related requirements:** FR-…, OQ-…
- **Related documents:** 11 §…

## Context
What is ambiguous or conflicting, with exact spec/workbook references.

## Options
1. Option A — description, consequences.
2. Option B — description, consequences.

## Decision
The chosen option, stated unambiguously.

## Rationale
Why, including academic correctness and parity impact.

## Consequences
- Formula/version impact:
- Affected modules/pages/reports:
- Migration/recalculation required:
- Tests required:

## Approval
- Approved by:
- Approval date:
- Effective from:
```

---

## 21. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial formula transcription, rounding rules, worked examples, boundary tests, trace contract, open decisions, ADR template. |
| 1.1 | 2026-12-06 | Documentation audit: corrected open-questions cross-reference. |

**Related documents:** [02 Requirements](02-REQUIREMENTS.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [10 API](10-API-DOCUMENTATION.md) · [12 Testing](12-TESTING-STRATEGY.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)