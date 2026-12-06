# ADR-005 — Role permissions and resource-scope enforcement

> **Status:** Accepted for the Member 1 foundation phase.
> **Date:** 2026-12-07
> **Deciders:** Member 1 (Foundation and Security)
> **Requirements:** `FR-AUTH-006`, `FR-USER-003`, `NFR-SEC-002`
> **Related:** [03 Roles](../03-USER-ROLES-AND-PERMISSIONS.md) · [08 Backend §5](../08-BACKEND-ARCHITECTURE.md) · [10 API](../10-API-DOCUMENTATION.md) · [ADR-004](ADR-004-authentication.md)

---

## 1. Context

`docs/08` §5.2 asks for a `PermissionService` that resolves role plus scope, and for resource
ownership to be checked in the application service. `docs/03` §7 lists proposed permission codes
and warns against shipping a string-wildcard evaluator. The provisional schema from ADR-001 has
`user_role` grants but no permission table, and Member 1 may not change existing tables.

Steps 6–8 add the setup and configuration endpoints that need these checks, so the authorization
model has to exist before those controllers are written.

## 2. Decision

1. **Explicit permission constants.** `com.cie.attainment.auth.permission.Permission` is the single
   list of permission codes with the breadth each needs. Codes follow
   `resource:action[:scope]` from `docs/03` §7. There is no wildcard parser: unlisted codes grant
   nothing and unknown roles grant nothing.
2. **One role→permission matrix in code.** `RolePermissionCatalog` maps each of the four confirmed
   roles (`SYSTEM_ADMIN`, `HOD_REVIEWER`, `COURSE_FACULTY`, `STUDENT`) to an immutable permission
   set, and drops permissions a grant's scope cannot carry. The matrix is testable without Spring.
   This is interim: ADR-001's provisional schema has no permission tables, and seeding them is a
   later, versioned configuration feature. Controllers never read the catalogue directly; they call
   `AuthorizationService`.
3. **Two-stage enforcement.**
   - `JwtAuthenticationFilter` loads live account state and grants on every request and puts the
     role codes (`ROLE_*`) and the effective permission codes into the security context as
     authorities, so `@PreAuthorize("hasAuthority('...')")` is available for coarse endpoint checks.
   - `AuthorizationService` makes the authoritative permission **and resource-scope** decision inside
     the application service, using resource ids loaded server-side. No caller id, role or scope is
     accepted from the client.
4. **Scope semantics** (`AuthorizationService.allows`):
   - `ANY` — any active grant (reference-data reads).
   - `INSTITUTION` — `GLOBAL` grant only.
   - `DEPARTMENT` — `GLOBAL` or a `DEPARTMENT` grant matching the resource's department.
   - `COURSE` — `GLOBAL`; a `DEPARTMENT` grant whose department owns the course; a `COURSE` grant on
     that course; or a `SECTION` grant on that course. A section grant also matches a section-specific
     request only when the section id is equal. An unknown context id never widens access.
   - `SECTION` — the above, except a `SECTION` grant must match both course and section.
   - `SELF` — the subject id must equal the authenticated user id.
5. **Deny-by-default responses.** Unauthenticated → `401 AUTH_SESSION_EXPIRED`; missing permission or
   scope mismatch → `403 AUTH_FORBIDDEN` with the shared error envelope. Denials are logged with the
   actor, permission code and resource ids; no student data is logged.
6. **`/api/me` advertises the effective permissions** so the UI can hide actions. The list is
   advisory; every endpoint re-checks.
7. **No schema change.** `V1`–`V12` are untouched. A permission/role configuration table is deferred
   until the configuration-governance requirement is approved (`OQ-09`).

## 3. Alternatives considered

| Alternative | Why not now |
|---|---|
| Seed permission tables in `V13` | Member 1 may not extend the schema for a capability that `docs/13` schedules as a later configuration feature; it would also pre-empt `OQ-09`. |
| Evaluate Spring `@PreAuthorize` expressions only | Expressions cannot safely compare a loaded resource's department or course without exposing repository calls in the controller layer. |
| Store permissions in the JWT | A revoked permission would survive until token expiry; `docs/03` requires assignment removal to take effect immediately. |
| String wildcard matching (`course:*:course`) | `docs/03` §7 explicitly forbids shipping a wildcard evaluator without tests; explicit constants are auditable. |

## 4. Consequences

- Adding a permission means adding a `Permission` constant, adding it to the roles that hold it, and
  adding a test. Missing a step denies access rather than granting it.
- `docs/03` role definitions are now executable; a documentation change to the matrix must change
  `RolePermissionCatalog` and its tests in the same PR.
- The permission list on `/api/me` may include codes for endpoints that do not exist yet. That is
  harmless and keeps the response shape stable.
- `STUDENT` permissions exist so the scope model can be tested, but no student endpoint is exposed;
  student scope remains gated by `OQ-11`.

## 5. Open items

| Item | Owner | Impact |
|---|---|---|
| Replace the in-code matrix with versioned, seeded permission configuration | Backend + academic owner | Blocked on `OQ-09` (who may change configuration and how it is approved). |
| Confirm the final permission-code names with the API contract | Backend | `docs/03` §7 is `[PROPOSED]`; any rename touches `Permission` and the frontend. |
| Decide whether a `SECTION` grant may reach course-wide marks | Academic owner | Current rule allows course-wide checks with no section and denies a different section; see §2.4. |
| Student endpoints and self-scope data access | Product owner | `OQ-11`. |
