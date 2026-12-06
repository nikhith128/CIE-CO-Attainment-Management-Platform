# Backend — CIE & CO Attainment Management Platform

Member 1 (Foundation and Security) backend. This module is built against the database team's
**provisional** Flyway schema in `src/main/resources/db/migration` (`V1`–`V11`).

## Prerequisites

- JDK 21 (Temurin 21 recommended)
- PostgreSQL 15+
- No global Maven installation is required; use the Maven Wrapper.

> **Windows note — which JDK is used.** The Maven Wrapper picks up `JAVA_HOME` first, then `PATH`.
> If another JDK is installed, point `JAVA_HOME` at JDK 21 for the session:
>
> ```powershell
> $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
> ```
>
> To make it permanent for your user account (optional):
>
> ```powershell
> [Environment]::SetEnvironmentVariable("JAVA_HOME", "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot", "User")
> ```
>
> Confirm with `.\mvnw.cmd -v` — it must print `Java version: 21...`.

## Environment variables

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL` | no | JDBC URL; defaults to `jdbc:postgresql://localhost:5432/cie_attainment` |
| `DB_USERNAME` | no | Database user; defaults to `cie_app` |
| `DB_PASSWORD` | **yes** | Database password; no default is stored in the repository |
| `APP_CORS_ALLOWED_ORIGINS` | no | Comma-separated browser origins; defaults to `http://localhost:5173` |
| `APP_IDEMPOTENCY_TTL` | no | How long an `Idempotency-Key` is retained for replay; defaults to `24h` |
| `APP_JWT_SECRET` | **yes** | HS256 signing secret (at least 32 bytes); no default is stored in the repository |
| `APP_JWT_TTL` | no | Access token lifetime; defaults to `60m` |
| `APP_AUTH_MFA_REQUIRED` | no | MFA hook; when `true`, password login returns `401 AUTH_MFA_REQUIRED`; defaults to `false` |
| `APP_BOOTSTRAP_INSTITUTION_CODE` | no | Optional one-time bootstrap institution code (requires `APP_BOOTSTRAP_ADMIN_*`) |
| `APP_BOOTSTRAP_INSTITUTION_NAME` | no | Optional one-time bootstrap institution name |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | no | Optional one-time bootstrap `SYSTEM_ADMIN` email (leave empty to disable) |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | no | Optional one-time bootstrap `SYSTEM_ADMIN` password |
| `APP_RETENTION_ENABLED` | no | Enables scheduled purge of expired revocations/idempotency/login attempts; defaults to `true` |
| `APP_RETENTION_LOGIN_ATTEMPT_MAX_AGE` | no | Retention window for `login_attempts`; defaults to `30d` |
| `SERVER_PORT` | no | HTTP port; defaults to `8080` |

## Commands

```powershell
# Unit and web-slice tests (no database required)
# cmd /c avoids PowerShell treating Maven's stderr warnings as a failed command.
cmd /c ".\mvnw.cmd -B test"; Write-Output "EXITCODE=$LASTEXITCODE"

# Compile only
.\mvnw.cmd -DskipTests package

# Run the API (requires a PostgreSQL database and DB_PASSWORD)
$env:DB_PASSWORD = "<local password>"
.\mvnw.cmd spring-boot:run

# PostgreSQL-backed integration tests (when a database/Testcontainers is available)
.\mvnw.cmd verify -Pintegration
```

Useful endpoints after startup:

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Health: `http://localhost:8080/actuator/health`

## Current status

| Step | Status |
|---|---|
| 1. Project skeleton | Complete |
| 2. Shared errors, correlation ID, pagination | Complete |
| 3. Audit helper and idempotency | Complete |
| 4. Authentication (JWT, MFA hook) | Complete |
| 5. RBAC and scope guards | Complete |
| 6. Setup APIs A (departments, years, semesters, sections, course catalogue) | Complete |
| 7. Setup APIs B (course detail, faculty assignment, COs) | Complete |
| 8. Policy/configuration versions | Complete |
| 9. Hardening and handoff | Complete |

See `docs/decisions/ADR-001-member1-provisional-schema.md` through `ADR-009-member1-hardening-and-handoff.md` for all schema assumptions, open items and handoff notes.

## Handoff notes for Members 2–4

1. **Before running or merging:** start Docker Desktop or provision PostgreSQL 15+ (`cie_attainment`), set `DB_PASSWORD`, and run `.\mvnw.cmd verify -Pintegration` to execute Flyway `V1`–`V12` and `PostgresFlywayAndLifecycleIT` for the first time.
2. **Authorization:** annotate controllers with `@PreAuthorize("hasAuthority('...')")` and enforce resource scope inside services via `AuthorizationService` (`requireCourse`, `requireDepartment`, `requireInstitution`, `requireAnyCourseRead`, `requireSelf`).
3. **Auditing & idempotency:** call `AuditService` inside `@Transactional` methods (`Propagation.MANDATORY`); register `POST` import/export/calculation/bulk routes in `app.idempotency.required-paths`.
4. **No formulas in Member 1:** `calculation_policy_versions` is ready to read via `CalculationPolicyRepository` / `CalculationPolicyService`; all attainment calculation logic belongs in Member 3.
