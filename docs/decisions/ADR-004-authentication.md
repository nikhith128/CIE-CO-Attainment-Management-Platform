# ADR-004 — Authentication and session handling

- **Status:** PROPOSED
- **Date:** 2026-12-07
- **Owner:** Member 1 (Foundation and Security)
- **Related:** `docs/10-API-DOCUMENTATION.md` §5.3 and §6.1, `docs/03-USER-ROLES-AND-PERMISSIONS.md`,
  `docs/08-BACKEND-ARCHITECTURE.md`, `AGENTS.md` §5 rule 4 and §9,
  `docs/decisions/ADR-001-member1-provisional-schema.md`, `ADR-003-audit-and-idempotency.md`

## Context

Member 1 owns sign-in, sign-out, `GET /api/me`, the JWT that later endpoints trust, the account
lockout behaviour in `docs/10` §5.3, and the first-administrator bootstrap. The database schema is
still **PROVISIONAL** and `V1`–`V12` have not been executed yet, so this step must be verifiable
without a running PostgreSQL instance.

## Decisions

### Token

1. **Stateless HS256 access token.** Claims are `iss`, `sub` (user UUID), `jti`, `iat`, `exp` and
   `inst` (institution UUID). Lifetime is 60 minutes by default (`APP_JWT_TTL`). There is no refresh
   token in phase 1; the user signs in again when the token expires.
2. **No authority in the token.** Roles and scopes are not claims. They are read from the database on
   every request, so disabling an account or revoking a grant takes effect immediately instead of at
   the next token expiry.
3. **Revocation by `jti`.** Logout writes the token ID to `auth_token_revocations` until its natural
   expiry. Repeating logout is a no-op. Rows are purged by the hardening-step job.
4. **Whole-second expiry.** JWT numeric-date claims have second precision, so the service truncates
   `iat`/`exp` to seconds and returns exactly the value encoded in the token. A `Clock` bean is
   injected so token, lockout and audit times are testable.

### Persistence

5. **Explicit JDBC read models, not JPA entities.** `UserAccount`, `UserRoleGrant`, revocation and
   login-attempt repositories are hand-written `NamedParameterJdbcTemplate` queries. The SQL schema
   is the source of truth; there is no `ddl-auto` drift between Java and the provisional migrations,
   and the no-database test profile stays honest.
6. **No schema change in this step.** The step uses the existing `users`, `roles`, `user_role` and
   `audit_logs` tables plus the `auth_token_revocations` and `login_attempts` tables from `V12`.
   No existing table or column is altered.

### Sign-in

7. **One identifier.** The documented `username` field carries the email address; `email` is accepted
   as a JSON alias. The value is trimmed and lower-cased before lookup, matching the schema's
   lower-case email constraint. The lookup is by email alone because ADR-001 fixes **one institution
   per deployment**; a multi-tenant deployment would need the institution in the login identifier.
8. **Generic failures.** Unknown email, wrong password and inactive account all return
   `401 AUTH_INVALID_CREDENTIALS`. An unknown email still performs one BCrypt comparison so response
   time does not disclose whether the account exists. Only `LOCKED` status is distinct
   (`401 AUTH_ACCOUNT_LOCKED`, also used for a derived lockout per the Step 4 decision).
9. **Derived lockout from `login_attempts`.** The default policy is 5 failures inside 15 minutes,
   locking for 15 minutes after the newest failure. Nothing is written to `users.status`, so a lock
   expires on its own and the threshold remains a configuration value rather than a hard-coded rule.
   Failure rows are written in a `REQUIRES_NEW` transaction so the evidence survives the sign-in
   rollback.
10. **Per-IP throttle.** Enough failures from one address inside the window return
    `429 RATE_LIMITED` before the account is looked up. A throttled caller is not itself recorded, so
    it cannot extend its own block. This is a database-derived limit, not a general request-rate
    limiter; exponential backoff is not implemented in phase 1.
11. **MFA hook only.** `app.auth.mfa-required` (default `false`) models the requirement without a
    second factor: when enabled, a correct password returns `401 AUTH_MFA_REQUIRED` and no token.
    The challenge/verify endpoints remain `[PENDING]`.
12. **Audit.** Successful sign-in and sign-out write an `audit_logs` row in the same transaction as
    the change. Login uses an explicit actor context because the security context is not populated
    yet; credentials are never included in the payload.
13. **No user enumeration through error details.** Validation errors keep the standard envelope but
    the response never says which credential was wrong.

### Bootstrap

14. **Environment-driven first administrator.** `BootstrapAdminRunner` is disabled unless
    `APP_BOOTSTRAP_ADMIN_EMAIL` and `APP_BOOTSTRAP_ADMIN_PASSWORD` are set. It creates the
    institution when its code is unknown, calls `seed_institution_defaults`, and creates the
    administrator only when the email does not exist. An existing account is never modified,
    promoted or password-reset by startup, so a deployment cannot silently escalate or overwrite a
    user.
15. **Identity follows `V10`.** The `SYSTEM_ADMIN` role is looked up by name; a missing role fails
    startup loudly rather than creating a partial administrator.

### Current user

16. **`GET /api/me` is always live.** It re-reads the account and active grants. `permissions` is an
    empty list until the RBAC step resolves the permission matrix; deny-by-default is the safe value
    in the meantime and the response shape does not change later.
17. **Invalid tokens stay anonymous.** The JWT filter never writes a response: a malformed, expired,
    revoked or inactive-user token simply leaves the request unauthenticated. Protected endpoints
    produce the standard `401` through the security entry point; public endpoints keep working even
    when a stale token is attached.
18. **Filter constructed inline.** `SecurityConfig` builds the filter directly instead of exposing a
    `Filter` bean, because Spring Boot would otherwise auto-register it with the servlet container
    and run it outside the security chain.

## Consequences

- Later members read the authenticated principal (`JwtPrincipal`) and must still call
  `CurrentUserService`/authorization checks for live account state; they must not trust roles from a
  client request.
- Account state changes do not require token invalidation, but logout does write a revocation row per
  token.
- The login and `/api/me` payloads match `docs/10` §6.1; `permissions` becomes populated in Step 5.
- The no-database test profile uses a test-only no-op `PlatformTransactionManager` so `MANDATORY`
  audit propagation and `REQUIRES_NEW` failure recording behave structurally. Real rollback,
  isolation, row locks and constraint behaviour are deferred to the Testcontainers integration
  profile.

## Open items

- `V1`–`V12` have never been executed; the JDBC queries in this step are compile/test-verified only
  and must be proven against PostgreSQL in the integration profile (Step 9).
- Password hashing is BCrypt because `users.password_hash` and ADR-001 fix it; the algorithm remains
  `[PENDING]` in `docs/08`, and a future Argon2id migration needs a rehash path.
- Purge of expired `auth_token_revocations` and `login_attempts` rows is a scheduled job for Step 9.
- `429 RATE_LIMITED` responses do not yet send a `Retry-After` header; the wait is the remaining
  lockout window. Add it when response-header handling is extended.
- Password reset, change-password and MFA challenge endpoints are `[PROPOSED]` and not built here.
- Institutional SSO and the student role's first-release scope remain `OQ-17` and `OQ-11`.
