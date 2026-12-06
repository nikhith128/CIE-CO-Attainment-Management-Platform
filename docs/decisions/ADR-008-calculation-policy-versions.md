# ADR-008 — Calculation policy versions and configuration governance

> **Status:** Accepted for the Member 1 foundation phase.
> **Date:** 2026-12-07
> **Deciders:** Member 1 (Foundation and Security)
> **Requirements:** `FR-ADMIN-001`, `FR-ADMIN-002`, `FR-CALC-002`, `NFR-SEC-002`
> **Related:** [02 Requirements](../02-REQUIREMENTS.md) · [10 API](../10-API-DOCUMENTATION.md) · [11 Calculations](../11-CALCULATION-LOGIC.md) · [ADR-001](ADR-001-member1-provisional-schema.md)

---

## 1. Context

Step 8 implements versioned calculation policy management over the provisional `calculation_policy_versions` table (`V6__policy_and_mapping_versions.sql`):

- `GET /api/calculation-policies` and `GET /api/calculation-policies/{policyId}`
- `POST /api/calculation-policies` (create `DRAFT`)
- `PATCH /api/calculation-policies/{policyId}` (edit `DRAFT` only)
- `POST /api/calculation-policies/{policyId}/validate`
- `POST /api/calculation-policies/{policyId}/approve` (aliased to `/activate`)
- `POST /api/calculation-policies/{policyId}/retire`

Member 1 must not implement any attainment calculation formulas; this module only stores, validates, approves and retires versioned configuration records.

## 2. Decision

1. **Explicit parameters on draft creation — no silent academic defaults in Java.**
   `CreateCalculationPolicyRequest` requires the caller to state weights, targets, thresholds, rounding mode/decimals, mark-inclusion rules (`OQ-08`), PO/PSO combine rule (`OQ-07`), CO blank-average rule (`OQ-26`), and `effectiveFrom` explicitly. The backend validates them instead of guessing unresolved academic decisions (`AGENTS.md` §5.1).
2. **Exact `BigDecimal` validation mirroring `V6` constraints.**
   `CalculationPolicyValidator` is pure and stateless, using `BigDecimal` only:
   - `formativeWeight + summativeWeight == 100.00` and `directWeight + indirectWeight == 100.00` (`422 POLICY_WEIGHTS_INVALID`)
   - `0 <= thresholdLevel1 <= thresholdLevel2 <= thresholdLevel3 <= 100` (`422 POLICY_THRESHOLDS_UNORDERED`)
   - `targetStudentScorePct` in `0..100`, `roundingDecimals` in `0..6`, `effectiveTo > effectiveFrom` (`400 VALIDATION_FAILED`)
3. **Effective-date non-overlap and approval freeze (`ADR-001` A10).**
   - `validate` and `approve` check `findOverlappingApprovedIds` using PostgreSQL `daterange` intersection (`&&`), rejecting overlaps with `409 POLICY_ALREADY_ACTIVE`. Conditional SQL emits `'infinity'::date` or `CAST(:effectiveTo AS date)` so untyped `null` dates are never bound.
   - Only `DRAFT` policies may be edited (`PATCH`) or approved (`POST .../approve` or `.../activate`); `APPROVED` and `RETIRED` versions return `409 POLICY_IN_USE` on `PATCH`, aligning with `protect_approved_policy()` in `V6`.
   - `RETIRE` is permitted only on `APPROVED` versions, optionally setting `effectiveTo` (`> effectiveFrom`) and `notes`.
4. **Approver role (`ADR-001` A15, `OQ-09`).**
   `SYSTEM_ADMIN` holds `config:approve:institution` in this phase. Both `/approve` and `/activate` route to `approve` so clients following `docs/10` §6.9 (`/activate`) and the Step 8 specification (`/approve`) work identically.
5. **Audit trail (`AuditService`).**
   Draft creation (`INSERT`), draft edits (`UPDATE`), approval (`APPROVE`), and retirement (`UPDATE` with reason `RETIRE`) are recorded via `AuditService` inside the same transaction. (`V6` also attaches `audit_row_change()` on `calculation_policy_versions`, per `ADR-001` A11.)

## 3. Consequences

- Calculation engine modules (Member 3) can resolve the active approved `CalculationPolicyVersion` for any institution/date without owning configuration CRUD.
- Still open: maker-checker separation (`OQ-09`) and `POST /api/calculation-policies/{policyId}/impact-preview` (`FR-ADMIN-009`), which depends on Member 2/3 course calculation tables.
