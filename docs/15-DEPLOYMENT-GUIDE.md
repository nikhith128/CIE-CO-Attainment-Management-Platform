# 15 — Deployment Guide

> **Document ID:** DOC-15
> **Status:** Baseline v1.0 — 2026-12-06. **All infrastructure choices are `[PROPOSED]`**; no hosting provider is confirmed (OQ-18).
> **Sources:** Official specification §26 (environments, deployment, CI/CD, operations, pilot); `AGENTS.md` §6, §14.
> **Related:** [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [12 Testing](12-TESTING-STRATEGY.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md) · [14 Git](14-GIT-COLLABORATION.md)

---

## 1. Environments

| Environment | Purpose | Data | Access |
|---|---|---|---|
| Local | Developer workstation | Synthetic only | Developer |
| CI | Automated build/test | Ephemeral Testcontainers | Pipeline |
| Test/Staging | Integration, UAT, pilot rehearsal | Sanitized copy | Project team, academic owner |
| Production | Live academic use | Real institutional data | Least privilege, audited |

**Rules**

- Separate credentials and databases per environment. Never share production secrets with staging.
- No real student data outside production. Staging uses sanitized or synthetic data.
- Production access is restricted, individually authenticated, and audited.
- Configuration is environment-based, not code branches.

---

## 2. Reference Topology `[PROPOSED]`

```mermaid
flowchart TB
    U["Users<br/>browser"] -->|HTTPS| RP["Reverse proxy / load balancer<br/>TLS · HSTS · rate limit"]
    RP --> FE["Frontend static app<br/>SPA"]
    RP --> API["Backend API<br/>1..n instances"]
    API --> DB[("PostgreSQL<br/>managed or institution-hosted")]
    API --> OBJ[("Object storage<br/>uploads + exports")]
    API --> Q["Job queue / jobs table"]
    W["Worker process<br/>1..n"] --> Q
    W --> DB
    W --> OBJ
    API --> OBS["Logs · metrics · alerts"]
    W --> OBS
    DB --> BK["Encrypted backups"]
    OBJ --> BK
```

| Component | Responsibility |
|---|---|
| Reverse proxy | TLS termination, HSTS, security headers, rate limiting, request size limits |
| Frontend | Static SPA build served over HTTPS |
| API | Stateless application instances behind the proxy |
| Worker | Same image, worker profile; imports, calculations, exports |
| PostgreSQL | System of record; exact numeric types |
| Object storage | Source workbooks, generated reports; private, signed URLs |
| Observability | Structured logs, metrics, traces (optional), alerts |
| Backup | Encrypted DB + object storage backups, restore-tested |

**Statelessness:** API instances hold no session-critical state in memory. Sessions are stored in the DB or a shared store if cookie sessions are used `[PENDING BD-01]`.

---

## 3. Prerequisites

| Requirement | Version `[PROPOSED]` |
|---|---|
| Java | 21+ |
| Node.js | Current LTS |
| PostgreSQL | 16+ |
| Container runtime | Docker/OCI compatible |
| Reverse proxy | Any TLS-capable proxy |
| Object storage | S3-compatible API or institution storage |
| CI runner | Repository-hosted or self-hosted |

- No build files exist yet; Phase 1 creates `pom.xml` and `package.json`.
- Pin exact versions in the build; do not rely on "latest".

---

## 4. Configuration and Secrets

### 4.1 Configuration sources

Priority: environment variables → profile config file → defaults (non-secret only).

```yaml
# application.yml (illustrative, no secrets)
spring:
  profiles:
    active: ${APP_PROFILE:local}
  datasource:
    url: ${DB_URL}
    username: ${DB_USER}
    password: ${DB_PASSWORD}
  jpa:
    open-in-view: false
server:
  port: ${PORT:8080}
  forward-headers-strategy: framework
app:
  storage:
    endpoint: ${STORAGE_ENDPOINT}
    bucket: ${STORAGE_BUCKET}
    region: ${STORAGE_REGION}
  security:
    allowed-origins: ${ALLOWED_ORIGINS}
  jobs:
    worker-enabled: ${WORKER_ENABLED:false}
```

### 4.2 Required variables (names illustrative)

| Variable | Secret | Purpose |
|---|---|---|
| `APP_PROFILE` | no | `local`, `test`, `staging`, `prod` |
| `DB_URL` | no | JDBC URL |
| `DB_USER` / `DB_PASSWORD` | yes | Database credentials |
| `STORAGE_ENDPOINT` / `STORAGE_BUCKET` | no | Object storage |
| `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY` | yes | Storage credentials |
| `ALLOWED_ORIGINS` | no | CORS allowlist |
| `SESSION_SECRET` | yes | Session/token signing (if used) |
| `SMTP_*` | yes | Optional email |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | no | Optional tracing |
| `LOG_LEVEL` | no | Logging threshold |

**Rules**

- Secrets live in a secret manager or environment injection; never in Git or images.
- Rotate credentials on a schedule and after any suspected exposure.
- Fail fast at startup if a required secret is missing.
- Never log secret values or full connection strings.
- Use different credentials per environment and per service (API vs worker where practical).

---

## 5. Build

### 5.1 Backend `[PROPOSED]`

```bash
# from backend/
mvn -B clean verify
# produces target/*.jar
```

- Build is reproducible; dependency versions pinned.
- Unit + architecture tests run in the build.
- Integration tests run with Testcontainers in CI.
- No secrets baked into the jar.
- Produce an SBOM and run dependency/container scans.

### 5.2 Frontend `[PROPOSED]`

```bash
# from frontend/
npm ci
npm run lint
npm run test
npm run build
# produces dist/
```

- `npm ci` uses the lockfile.
- Build-time public config only (API base URL); no secrets in the bundle.
- Source maps kept private or uploaded to error tracking, not served publicly.
- Cache-busting asset names; long-lived immutable caching for hashed assets.

### 5.3 Container images `[PROPOSED]`

| Image | Contents |
|---|---|
| `cie-api` | JRE + application jar, non-root user |
| `cie-worker` | Same artifact, worker profile |
| `cie-web` | Static frontend + minimal server or served by proxy |

**Image rules**

- Multi-stage build; minimal runtime base.
- Non-root user; read-only filesystem where possible.
- No shell/package manager in the final image if avoidable.
- Healthcheck defined.
- Image tagged with version + immutable digest; no `latest` in production.
- Scan images; fail on agreed severity.

---

## 6. Local Development `[PROPOSED]`

```yaml
# docker-compose.yml (illustrative)
services:
  db:
    image: postgres:16
    environment:
      POSTGRES_DB: cie
      POSTGRES_USER: cie
      POSTGRES_PASSWORD: local-only
    ports: ["5432:5432"]
    volumes: ["cie-db:/var/lib/postgresql/data"]
  storage:
    image: minio/minio
    command: server /data --console-address ":9001"
    environment:
      MINIO_ROOT_USER: local
      MINIO_ROOT_PASSWORD: local-only
    ports: ["9000:9000", "9001:9001"]
    volumes: ["cie-obj:/data"]
volumes:
  cie-db:
  cie-obj:
```

- Local credentials are throwaway and never reused.
- Run migrations on startup in local only; never auto-migrate production.
- Seed synthetic data only.
- Provide a documented one-command bootstrap once build files exist.

---

## 7. Database Deployment and Migrations

- Migrations are versioned, forward-only SQL (Flyway `[PROPOSED]`).
- The application does **not** auto-migrate production; a release step runs migrations explicitly.
- Back up before a migration; verify the backup.
- Run migrations in a transaction where the engine permits; otherwise use a staged plan.
- Test migrations on a restored production-like snapshot in staging.
- Destructive changes follow expand → migrate → contract across releases.

**Release sequence**

```text
1. Verify backup + restore point
2. Put app in maintenance/read-only mode if required
3. Run migrations
4. Deploy new API/worker
5. Deploy new frontend
6. Smoke tests
7. Exit maintenance mode
8. Verify jobs, login, a calculation, an export
```

**Rollback**

- Forward-only schema: roll back app code only if the schema is backward compatible.
- For destructive changes, use the expand/contract plan and a documented data rollback.
- Never restore a production backup over production without an approved incident procedure.

---

## 8. Object Storage

- Private buckets; no public ACLs.
- Uploads validated (type/size/content), scanned, and stored outside the web root.
- Downloads use short-lived signed URLs with authorization checks.
- Lifecycle rules for drafts/temp exports; retain source files per policy.
- Server-side encryption at rest; TLS in transit.
- Separate prefixes/buckets per environment.
- Never store secrets or database backups in the same public bucket.

---

## 9. Reverse Proxy and TLS

| Control | Setting |
|---|---|
| TLS | 1.2+; strong ciphers; automated certificate renewal |
| HSTS | Enabled after confirming HTTPS-only |
| Security headers | CSP, `X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors` |
| Request limits | Body size cap; upload caps; timeouts |
| Rate limiting | Auth and expensive endpoints |
| Compression | Enabled for text assets |
| CORS | Explicit allowlist; credentials only for approved origins |
| Client IP | Forwarded correctly; trusted proxy configuration |
| Health | Proxy checks API readiness, not just liveness |

- Redirect HTTP → HTTPS.
- Do not expose the database, object storage console, or worker ports publicly.
- Keep admin/diagnostic endpoints behind authentication and network restrictions.

---

## 10. Scaling and Availability

| Concern | Approach |
|---|---|
| API | Horizontal scaling behind the proxy; stateless |
| Worker | Independent scaling; DB-backed queue with `SKIP LOCKED` |
| DB | Connection pooling; read replicas optional `[OPTIONAL]` |
| Storage | Managed/durable object storage |
| Sessions | Shared store if not token-based |
| Jobs | Idempotent; survive restarts; bounded retries |
| Backpressure | Queue limits; `429`/`503` under overload |
| Single points | Identify and mitigate DB/proxy/storage dependency |

- Do not scale by adding in-memory state.
- Set pool sizes deliberately; too many connections can overwhelm PostgreSQL.
- Long-running exports/calculations always go through workers.

---

## 11. Observability and Operations

**Logs**

- Structured JSON: timestamp, level, service, `correlationId`, route, status, duration, user ID (non-PII), no student data.
- Central aggregation with retention.
- No secrets, tokens, full student rows, or raw uploads.

**Metrics**

- Request rate/latency/errors; DB pool; job queue depth/duration/failures; calculation duration; import/export sizes; storage usage.
- Health: liveness (process) and readiness (DB, storage, worker) separately.

**Alerts**

- Error-rate threshold, job failure spike, queue backlog, DB unavailable, backup failure, disk/storage threshold, certificate expiry.

**Operations dashboard (spec §26)**

- Job failures, import queue, export queue, error rate, uptime, database health, backup status, audit review.

**Runbooks required**

- Deploy, rollback, restore, rotate secret, failed migration, stuck job, storage outage, certificate renewal, incident response.

---

## 12. Backup and Restore

| Item | Requirement |
|---|---|
| Frequency | Scheduled DB + object storage backups `[PENDING policy]` |
| Encryption | At rest and in transit |
| Retention | Per institutional policy `[PENDING]` |
| Location | Separate from production; access-controlled |
| Verification | Automated integrity check; periodic restore drill |
| RTO/RPO | Defined and tested `[PENDING]` |

**Restore drill**

1. Provision an isolated environment.
2. Restore the latest DB backup and object storage snapshot.
3. Run migrations to the expected version.
4. Verify row counts, key constraints, a sample calculation, and a report download.
5. Record duration, issues, and sign-off.
6. Never drill against production.

---

## 13. Security Hardening Checklist

- [ ] TLS everywhere; HSTS; secure headers.
- [ ] Least-privilege DB and storage credentials.
- [ ] No default passwords; secrets injected.
- [ ] Non-root containers; read-only filesystems where possible.
- [ ] Network segmentation: DB/storage/worker not public.
- [ ] Rate limits and upload caps.
- [ ] Dependency and image scanning in CI.
- [ ] Audit logging enabled and immutable.
- [ ] Backups encrypted and restore-tested.
- [ ] Production access via individual accounts + MFA where available.
- [ ] No PII in logs/metrics.
- [ ] Incident and breach response contacts documented.
- [ ] Penetration/security review before go-live.

---

## 14. Release and Rollback Procedure

**Pre-release**

- [ ] Release tag created; CI green; images scanned.
- [ ] Migrations reviewed and staged-tested.
- [ ] Backup verified.
- [ ] Staging smoke + UAT passed.
- [ ] Rollback plan and owner identified.
- [ ] Change window communicated.

**Release**

- [ ] Deploy migrations.
- [ ] Deploy API/worker; wait for readiness.
- [ ] Deploy frontend.
- [ ] Smoke: login, course read, marks save, calculation, export, audit entry.
- [ ] Monitor errors/latency/jobs for the agreed window.

**Rollback triggers**

- Sustained error rate, failed migration, data corruption, auth outage, calculation mismatch.

**Rollback steps**

- Stop rollout; route traffic to the previous healthy version if available.
- If schema changed, follow the documented compatibility plan; do not blindly down-migrate.
- Preserve logs and state for investigation.
- Communicate status and follow up with a post-incident review.

---

## 15. Pilot and Go-Live

Per spec §26, start small.

**Pilot**

1. One course, one faculty group, one department reviewer.
2. Reconcile the roster by USN.
3. Enter/import marks; run calculation.
4. Compare every output with the approved workbook/reference dataset; classify differences.
5. Generate reports/exports; verify metadata and version.
6. Collect usability and performance feedback.
7. Fix S1/S2 issues; re-run parity.

**Expansion**

- Add courses/departments in waves.
- Keep a rollback path to the prior process during the pilot.
- Train by role; provide quick-reference guides.
- Monitor adoption, job failures, and support tickets.

**Go-live checklist**

- [ ] All release gates in `12` pass.
- [ ] Pilot parity signed off by the academic owner.
- [ ] Backups and restore drill verified.
- [ ] Monitoring/alerts live.
- [ ] Runbooks published.
- [ ] Support contacts and escalation defined.
- [ ] Data retention and privacy approved.
- [ ] Rollback plan rehearsed.

---

## 16. Open Deployment Decisions

| ID | Decision | Blocks |
|---|---|---|
| DEP-01 | Cloud vs on-prem vs hybrid (OQ-18) | Topology, storage, backup |
| DEP-02 | Managed vs institution-hosted PostgreSQL | Ops model |
| DEP-03 | Object storage provider | Uploads/exports |
| DEP-04 | Session store (DB vs Redis) | Scaling, auth |
| DEP-05 | Job queue (DB table vs broker) | Worker design |
| DEP-06 | RTO/RPO and retention periods | Backup policy |
| DEP-07 | Domain, DNS, certificates | TLS/go-live |
| DEP-08 | Email provider | Notifications |
| DEP-09 | Observability stack | Operations |
| DEP-10 | Data residency/legal requirements | Hosting region |

---

## 17. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial environments, topology, config, build, migrations, storage, proxy, scaling, observability, backup, security, release/rollback, pilot. |
| 1.1 | 2026-12-06 | Documentation audit: corrected deployment/operations/pilot specification citations. |

**Related documents:** [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [12 Testing](12-TESTING-STRATEGY.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md) · [14 Git](14-GIT-COLLABORATION.md)