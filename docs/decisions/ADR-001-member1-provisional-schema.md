# ADR-001 — Member 1 provisional schema strategy

- **Status:** PROPOSED / PROVISIONAL
- **Date:** 2026-12-06
- **Owner:** Member 1 (Foundation and Security)
- **Related:** `docs/09-DATABASE-SCHEMA.md`, `docs/11-CALCULATION-LOGIC.md`, `docs/02-REQUIREMENTS.md` §8, `docs/08-BACKEND-ARCHITECTURE.md`

## Context

The database team has committed a provisional schema as Flyway migrations `V1`–`V11` on `main`.
The schema is not final, but Member 1 needs a stable contract for authentication, RBAC, setup data
and policy versions. Rewriting or duplicating the database team's tables would create merge
conflicts and two sources of truth.

## Decision

1. **Do not modify `V1`–`V11`.** Member 1 uses the existing tables as-is.
2. Add **one provisional migration**, `V12__member1_auth_and_idempotency.sql`, containing only new
   tables required by Member 1:
   - `auth_token_revocations` — JWT `jti` revocation so logout invalidates a token before expiry.
   - `login_attempts` — failed-login counting, temporary lockout and rate limiting.
   - `idempotency_keys` — durable `Idempotency-Key` replay protection for POST endpoints.
3. Every new table follows the existing conventions: UUID primary key, `timestamptz`, snake_case,
   `created_at`/`updated_at`/`updated_by`, explicit indexes and foreign keys.
4. The migration header is marked **PROVISIONAL**. If the database team changes the schema, this
   migration may be renumbered, extended or folded into the final schema before release.
5. Role→permission mapping stays in explicit Java constants for this phase. The existing `roles`
   and `user_role` tables are the source of role grants and scopes. No `permissions` table is added
   until the database team confirms one.

## Schema assumptions

| # | Assumption | Impact if wrong |
|---|---|---|
| A01 | Login identifier is the user's email, normalized to lower case. | Login request/response and unique lookup must change. |
| A02 | One institution per deployment. `users.email` is unique per institution, so login by email is unambiguous only with one institution. | Multi-institution deployments need an institution code in the login request. |
| A03 | `users.status` values are `ACTIVE`, `INACTIVE`, `LOCKED`. Only `ACTIVE` users may authenticate. | Account-state handling changes. |
| A04 | `users.mfa_enabled` is the MFA hook. No MFA secret or recovery-code table exists yet. | TOTP enrolment needs a new table/columns. |
| A05 | Passwords are hashed with BCrypt in `users.password_hash`. SSO users may have `NULL`. | Argon2id migration needs a rehash path. |
| A06 | Role grants live in `user_role`; `scope_type` is `GLOBAL`, `DEPARTMENT`, `COURSE` or `SECTION`. | Scope resolution changes. |
| A07 | `course_faculty` is the functional teaching assignment. Faculty course access is granted by an active `course_faculty` row **or** an explicit `COURSE`/`SECTION` role grant. | Access decisions change. |
| A08 | `courses` is a catalog row (department-level). Academic year, semester and section are carried by `course_faculty`, `enrollments` and `assessments`; they are **not** columns on `courses`. | The course setup API cannot filter directly by year/semester without a join. |
| A09 | `course_outcomes` rows define the real CO list. `courses.expected_co_count` is informational only; the count is configurable and bounded to 1–20. | CO generation/validation changes. |
| A10 | `calculation_policy_versions` is the single source of policy versions. Approved rows are frozen by the database trigger. | Approval workflow changes. |
| A11 | `audit_logs` is append-only and is the authoritative audit store. Existing row-audit triggers remain active for the tables listed in `V4`/`V6`. | Service-level audit may add a second row-diff entry for those tables; deduplication can be added later. |
| A12 | Soft delete uses `deleted_at`; Member 1 does not hard-delete business records. | Deletion semantics change. |
| A13 | All timestamps are stored in UTC (`timestamptz`); the institution timezone is a presentation concern. | Reporting dates may shift. |
| A14 | Sections belong to one department, academic year and semester (`sections`). Course-faculty section assignment must be consistent with the course's department. | Cross-department assignment validation changes. |
| A15 | The `SYSTEM_ADMIN` role approves policy versions in this phase. Maker-checker separation is not enforced yet (OQ-09). | Approval permissions and workflow change. |
| A16 | `STUDENT` role and self-scope are implemented, but student-facing endpoints are deferred (OQ-11). | Student access scope changes. |
| A17 | Access tokens are stateless JWTs (HS256, 60-minute TTL) with no refresh token in this phase. Logout revokes the `jti` in `auth_token_revocations`. | Session model and logout behaviour change. |
| A18 | Idempotency keys are scoped per actor + HTTP method + path, retained for 24 hours, and a reused key with a different payload returns `409`. | Replay semantics change. |

## Consequences

- Member 1 can build against a stable, documented contract without blocking the database team.
- `V12` is additive and isolated; reverting it in development is a matter of dropping the three new
  tables (Flyway history must still be handled correctly).
- If the database team finalises a different schema, `V12` and the affected entities/repositories
  are the only places to change.
- Existing row-audit triggers and service-level audit may produce duplicate entries for the same
  change until the team agrees on one mechanism.

## Open items carried forward

- OQ-03: 5 or 6 COs — the schema supports any count; no default is assumed.
- OQ-09: who may change weights/thresholds and approve policy versions.
- OQ-11: whether student access is in first-release scope.
- OQ-17: institutional SSO.
