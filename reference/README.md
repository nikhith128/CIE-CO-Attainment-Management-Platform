# Reference Materials — Status Register

> Status: ACTIVE REGISTER
> Last verified: 2026-12-06
> Purpose: Track the authoritative source documents for the CIE & CO Attainment Management Platform.

This folder is the designated home for immutable reference material. It records what exists, what is missing, and what must be verified before implementation. No reference file has been moved, renamed, or modified by the documentation work.

## 1. Expected Reference Files

| Expected file | Purpose | Status | Actual location / note |
|---|---|---|---|
| `project-specification.pdf` | Official requirements blueprint and formula catalog | **AVAILABLE — not at this path** | `docs/CIE_CO_Attainment_Platform_Specification.pdf` (13 pages). Left in place per the "do not move or rename reference files" rule. |
| `official-cie-workbook.xlsx` | Official CIE workbook (`1BCS302-OOPJ.xlsx`) that defines the academic calculation rules | **MISSING** | No `.xlsx`, `.xls`, `.xlsm`, or `.csv` file exists anywhere in the repository. |

## 2. What Was Successfully Analyzed

- `docs/CIE_CO_Attainment_Platform_Specification.pdf` — full text extracted and analyzed (30 sections, 13 pages).
  - Workbook inventory and audit (sheet dimensions, formula counts, roster counts, `#REF!` findings).
  - User roles and permissions.
  - Frontend screens and UX requirements.
  - Backend architecture, proposed database tables, Excel import/export rules.
  - Formula catalogs for CIE totals, IA student CO calculations, formative/summative attainment, CES, CO attainment, PO/PSO attainment, and action plans.
  - Configuration rules, API design, security, NFRs, testing, reports, deployment, roadmap, and decisions requiring academic approval.
- `README.md` — repository intent, recommended stack, folder structure, and build order.
- Repository scaffold — feature/package folders exist as empty `.gitkeep` placeholders.

## 3. What Is Missing or Inaccessible

| Missing item | Impact | Resolution required |
|---|---|---|
| `1BCS302-OOPJ.xlsx` (official CIE workbook) | Cell-level formula verification, sheet/cell citations, roster reconciliation, `#REF!` investigation, and Excel-parity test data cannot be completed. | Academic owner must supply a sanitized copy. Place it at `reference/official-cie-workbook.xlsx` **without real student names/USNs**, or share it through an approved secure channel. |
| Approved academic policy decisions | Calculation rules such as missing-mark denominators, CES Q6 behaviour, 5-vs-6 CO count, and PO/PSO combined grade remain unconfirmed. | Record decisions in `docs/decisions/` using the decision-log template described in `docs/11-CALCULATION-LOGIC.md`. |
| Confirmed technology decision record (ADR) | The spec and README call the stack "recommended"; no formal approval exists. | Add an ADR before coding begins. |
| Design reference / brand assets | No final visual identity has been supplied. UI guidance is marked as proposed. | Supply brand assets or approve the proposed design system in `docs/06-UI-UX-GUIDELINES.md`. |

> **Privacy warning:** the official workbook contains real student identifiers (186–221 USNs were observed in the inspected file per the specification). Do not commit raw student data to Git. A sanitized/anonymized copy is required for the repository.

## 4. How the Missing Workbook Affects the Documentation

All calculation documentation in `docs/11-CALCULATION-LOGIC.md` is transcribed from the specification's formula catalog (spec §11–17 and §23), not from a direct workbook inspection during this documentation pass. Each formula is therefore labelled:

- `[CONFIRMED — SPEC]` — the formula text and observed behaviour are stated in the official specification.
- `[PENDING — WORKBOOK VERIFICATION]` — the specification itself flags the rule as ambiguous, anomalous, or requiring academic confirmation.
- `[PENDING — APPROVAL]` — an academic or technical decision is required before implementation.

No formula has been guessed, simplified, or replaced.

## 5. Workbook Intake Checklist (Complete Before Calculation Coding)

When the workbook is supplied, the reviewer must:

1. Record the exact file name, version, checksum, and academic year.
2. Confirm the sheet list: `CIE-I`, `CIE-II`, `CIE-III`, `IA`, `Course End Survey (CES)`, `CO Attainment`, `PO ATTAINMENT`, `Action Plan`.
3. Reconcile the student roster across CIE-I, CIE-II, and CIE-III. Confirm the official cohort.
4. Investigate the 106 `#REF!` cells reported in `IA` rows 202 and 205–209.
5. Confirm whether the course uses CO1–CO5 or CO1–CO6.
6. Confirm the CES Q6 formula intent (it excludes rating categories 0 and 1 while Q1–Q5 include all five).
7. Confirm the summative source (CIE-I `S` column / SEE score), its maximum (50), and target (60% = 30).
8. Confirm PO/PSO mapping strength scale (0–3), labels, direct/indirect separation, and whether a combined final PO/PSO value is required.
9. Confirm missing / absent / withheld / exempt / zero mark treatment and denominator rules.
10. Sign off a reference dataset with expected results for Excel-parity testing.
11. Sanitize the file (remove or replace personal data) before storing or committing it.

## 6. Canonical Reference Locations

| Material | Canonical location |
|---|---|
| Requirements blueprint (PDF) | `docs/CIE_CO_Attainment_Platform_Specification.pdf` |
| Official workbook (when supplied) | `reference/official-cie-workbook.xlsx` |
| Academic decision log | `docs/decisions/` (one Markdown record per decision) |
| OpenAPI contract (future) | `docs/api/openapi.yaml` |
| Documentation set | `docs/01-…` through `docs/16-…` |

## 7. Change Control

Reference files are **read-only**. If a newer specification or workbook version is supplied:

1. Do not overwrite the old file.
2. Add the new file with a version suffix.
3. Record the change in this register and in `docs/decisions/`.
4. Re-run the calculation parity analysis and update `docs/11-CALCULATION-LOGIC.md`.
