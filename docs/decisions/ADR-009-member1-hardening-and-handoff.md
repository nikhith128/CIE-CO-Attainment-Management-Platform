# ADR-009 — Member 1 hardening, integration profile and team handoff

> **Status:** Accepted for the Member 1 foundation phase.
> **Date:** 2026-12-07
> **Deciders:** Member 1 (Foundation and Security)
> **Requirements:** `NFR-SEC-001`–`006`, `NFR-REL-001`, `docs/12` §6–§9
> **Related:** [backend/README.md](../../backend/README.md) · [ADR-001](ADR-001-member1-provisional-schema.md) · [ADR-004](ADR-004-authentication.md) · [ADR-008](ADR-008-calculation-policy-versions.md)

---

## 1. Context

Step 9 closes Member 1 (Foundation and Security) before handing the branch off to Members 2–4. The remaining items carried from Steps 1–8 were:

1. Returning `Retry-After` on `429 RATE_LIMITED` (`ADR-004` open item, `docs/10` §5.3).
2. Purging expired `auth_token_revocations`, `idempotency_keys`, and aged `login_attempts` rows (`ADR-004` open item, `V12`).
3. Explicit PostgreSQL `Timestamp` parameter binding in JDBC auth/retention queries so `pgjdbc` never rejects bare `java.time.Instant` values.
4. Security response headers (`X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff`).
5. Automated architectural-boundary, OpenAPI-contract, and PostgreSQL integration-profile (`-Pintegration`) verification.

## 2. Decision

1. **`Retry-After` via `RateLimitException`.**
   `AuthenticationService` throws `RateLimitException` carrying the lockout window duration in seconds; `GlobalExceptionHandler` emits the `Retry-After` HTTP header alongside the standard `429 RATE_LIMITED` `ApiError` envelope.
2. **Configurable retention cleanup (`SecurityRetentionService`).**
   `SecurityRetentionService` runs on a configurable UTC cron (`app.retention.cron`, disabled in the database-less `test` and `integration` profiles via `app.retention.enabled=false`) to delete expired `auth_token_revocations`, expired `idempotency_keys`, and `login_attempts` older than `app.retention.login-attempt-max-age` (default `30d`). No business or audit tables are modified.
3. **JDBC `Timestamp.from(...)` binding.**
   All `Instant` bind parameters in `JdbcUserAccountRepository`, `JdbcRevokedTokenRepository`, `JdbcLoginAttemptRepository`, and `JdbcIdempotencyRepository` pass `java.sql.Timestamp.from(...)` explicitly.
4. **Architectural and OpenAPI boundary tests.**
   - `ArchitectureBoundaryTest` verifies at the class level that no `@RestController` injects a `*Repository` or `NamedParameterJdbcTemplate`, and that no Member 2–4 calculation, attainment, marks, survey, action-plan or Apache POI classes exist in Member 1.
   - `OpenApiSmokeTest` verifies `/v3/api-docs` exposes all 19 Member 1 paths and zero out-of-scope calculation/attainment paths.
5. **Dual-mode PostgreSQL integration profile (`-Pintegration`).**
   `PostgresFlywayAndLifecycleIT` + `application-integration.yml` run `V1`–`V12` Flyway migrations, Hibernate `ddl-auto: validate`, `audit_logs` append-only checks, token revocation/purge, idempotency replay, and policy freeze/overlap checks against either Testcontainers (when Docker is running) or `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`.

## 3. Verification status and handoff caveat

- Unit, security, RBAC/IDOR, architectural boundary, OpenAPI smoke and web-slice tests pass under the `test` profile (`.\mvnw.cmd -B test`).
- `-Pintegration` (`.\mvnw.cmd verify -Pintegration`) compiles cleanly and was reported passing locally against PostgreSQL 19 (`cie_attainment_it`) by the project owner; CI should still run `-Pintegration` against a clean database on every PR.
