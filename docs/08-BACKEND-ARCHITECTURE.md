# 08 — Backend Architecture

> **Document ID:** DOC-08
> **Status:** Baseline v1.0 — 2026-12-06. Stack is spec-recommended; supporting choices are **proposed**.
> **Sources:** Official specification §7–§10, §19–§23; repository `backend/src/main/java/com/cie/attainment` scaffold.
> **Related:** [07 Frontend](07-FRONTEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [10 API](10-API-DOCUMENTATION.md) · [11 Calculations](11-CALCULATION-LOGIC.md)

---

## 1. Confirmed vs Proposed

| Decision | Status | Note |
|---|---|---|
| Java 21+ / Spring Boot REST API | `[CONFIRMED — SPEC]` | Spec §7. |
| PostgreSQL | `[CONFIRMED — SPEC]` | Exact numeric storage. |
| Apache POI import/export | `[CONFIRMED — SPEC]` | Not the calculation engine. |
| Package-by-feature modular monolith | `[PROPOSED]` | Matches the existing package scaffold. |
| Spring Boot 3.x | `[PROPOSED]` | Version pinned at Phase 1. |
| Maven | `[PROPOSED]` | Gradle is acceptable if approved. |
| Flyway migrations | `[PROPOSED]` | Versioned schema. |
| Spring Data JPA | `[PROPOSED]` | Simple CRUD; explicit SQL for complex reads. |
| DB-backed job queue | `[PROPOSED]` | Sufficient initially; broker can replace later. |
| PDFBox or OpenPDF | `[CONFIRMED — SPEC, LICENCE PENDING]` | Choose after licence review. |
| Spring Security | `[PROPOSED]` | Supports RBAC + method security. |
| Object storage provider | `[PENDING]` | S3-compatible abstraction recommended. |

> There is no `pom.xml` yet. Build/toolchain creation belongs to Phase 1.

---

## 2. Architectural Style

**Modular monolith**, deployed as one API plus independently scalable worker processes.

- Modules are organized by business capability, not technical layer.
- Each module owns its domain model, services, persistence, and REST controllers.
- Cross-module access goes through a published module service interface, not another module's repository.
- The calculation module is pure and framework-light; it must be testable without Spring, a database, or Excel.
- Long-running work is asynchronous and observable.

```mermaid
flowchart TB
    subgraph Edge["HTTP edge"]
        F["Security filter chain<br/>auth · CORS · rate limit · correlation"]
    end

    subgraph Modules["Application modules"]
        AUTH["auth"]
        INST["institution"]
        COURSE["course"]
        STU["student"]
        ASSESS["assessment"]
        MARKS["marks"]
        CALC["calculation"]
        SURVEY["survey"]
        ATTAIN["attainment"]
        ACTION["actionplan"]
        REPORT["reporting"]
        EXCEL["excel"]
        AUDIT["audit"]
        NOTIF["notification"]
        CONFIG["configuration"]
        JOBS["jobs"]
        STORAGE["storage"]
        COMMON["common"]
    end

    DB[("PostgreSQL")]
    OBJ[("Object storage")]

    F --> Modules
    AUTH --> DB
    INST --> DB
    COURSE --> DB
    STU --> DB
    ASSESS --> DB
    MARKS --> DB
    CALC --> DB
    SURVEY --> DB
    ATTAIN --> DB
    ACTION --> DB
    REPORT --> DB
    REPORT --> OBJ
    EXCEL --> OBJ
    EXCEL --> DB
    AUDIT --> DB
    NOTIF --> DB
    CONFIG --> DB
    JOBS --> DB
    STORAGE --> OBJ
```

---

## 3. Module Responsibilities

Aligned with the existing package scaffold under `com.cie.attainment`.

| Package | Responsibility | Key services | Owns (primary tables) | Depends on |
|---|---|---|---|---|
| `auth` | Login, logout, password reset, session/token, `/me`, role/scope resolution | `AuthenticationService`, `TokenService`, `PermissionService`, `CurrentUserService` | `users`, `roles`, `user_roles` | `common`, `audit` |
| `institution` | Institution, departments, (branches), academic years, semesters, sections | `InstitutionService`, `DepartmentService`, `AcademicCalendarService`, `SectionService` | `institutions`, `departments`, `branches`, `academic_years`, `semesters`, `sections` | `common`, `audit` |
| `course` | Courses, COs, POs, PSOs, faculty assignment, CO–PO/PSO mapping | `CourseService`, `CourseOutcomeService`, `FacultyAssignmentService`, `OutcomeMappingService` | `courses`, `course_faculty`, `course_outcomes`, `program_outcomes`, `program_specific_outcomes`, `co_po_mappings` | `institution`, `auth`, `audit` |
| `student` | Students, roster, enrolment, reconciliation | `StudentService`, `EnrollmentService`, `RosterService` | `students`, `enrollments` | `institution`, `course`, `audit` |
| `assessment` | Assessments, questions, choice groups, templates, publish/lock | `AssessmentService`, `QuestionService`, `ChoiceGroupService`, `AssessmentTemplateService`, `AssessmentStateService` | `assessments`, `assessment_questions`, `question_choice_groups`, `question_choice_members`, `question_co_mapping`, `assessment_templates` | `course`, `audit` |
| `marks` | Marks entry, validation, status, attendance, import orchestration | `MarksService`, `MarksValidationService`, `AttendanceService`, `MarksLockService` | `student_marks`, `attendance` | `assessment`, `student`, `audit` |
| `calculation` | Deterministic CIE/CO/PO/PSO engine, policy application, traces, runs | `CalculationEngine`, `CieTotalCalculator`, `StudentCoCalculator`, `AttainmentCalculator`, `PoPsoCalculator`, `CalculationRunService`, `PolicyResolver` | `calculation_runs`, `student_co_results`, `course_co_attainment`, `po_pso_results` | `configuration`, `marks` (read), `survey` (read), `course` |
| `configuration` | Thresholds, weights, targets, counts, policy versions, templates config | `ConfigurationService`, `PolicyVersionService`, `ImpactPreviewService` | `calculation_policy_versions`, `assessment_config` | `common`, `audit` |
| `survey` | CES templates, questions, publish window, responses, analytics | `SurveyService`, `SurveyResponseService`, `SurveyAnalyticsService`, `AnonymityService` | `survey_templates`, `survey_questions`, `survey_rating_options`, `survey_responses`, `survey_answers` | `course`, `student`, `audit` |
| `attainment` | Read models and dashboards for CO/PO/PSO results; drill-down | `CoAttainmentQueryService`, `PoPsoQueryService`, `DrilldownService` | Reads calculation tables | `calculation`, `course` |
| `actionplan` | Gap detection, draft observations, actions, review workflow | `GapDetectionService`, `ActionPlanService`, `ActionPlanDraftService`, `ReviewService` | `action_plans`, `action_plan_actions` | `attainment`, `course`, `audit`, `notification` |
| `reporting` | Report assembly, snapshots, export orchestration | `StudentReportService`, `CourseReportService`, `ReportSnapshotService`, `ExportJobService` | `report_snapshots`, `export_jobs` | `calculation`, `storage`, `storage`, `audit` |
| `excel` | POI import/export, template generation, preview, validation | `WorkbookReader`, `RosterImporter`, `MarksImporter`, `MappingImporter`, `WorkbookWriter`, `ImportValidationService` | `import_jobs` | `student`, `marks`, `assessment`, `storage` |
| `audit` | Audit events, query, retention | `AuditService`, `AuditQueryService`, `AuditContext` | `audit_logs` | `common` |
| `notification` | In-app/email notifications, preferences | `NotificationService`, `NotificationQueryService` | `notifications` | `auth`, `common` |
| `jobs` | Job scheduling, workers, status, retry | `JobService`, `JobWorker`, `JobRetryPolicy` | `import_jobs`, `export_jobs`, `calculation_runs` (status columns) | All job producers |
| `storage` | File storage abstraction, signed links, metadata | `ObjectStorage`, `FileMetadataService` | (storage metadata / `import_jobs` refs) | `common` |
| `common` | Errors, config, utilities, pagination, correlation | `ApiError`, `GlobalExceptionHandler`, `CorrelationIdFilter`, `PageResponse` | — | — |

**Boundary rule:** modules may depend on lower-level shared modules, never on a peer's internals. Enforce with ArchUnit tests.

---

## 4. Layers and Dependency Direction

```text
REST Controller  →  Application Service  →  Domain  →  Repository  →  PostgreSQL
        │                    │                │
        └── DTO/mapper       └── transaction  └── pure rules/trace
```

| Layer | Contains | Must not |
|---|---|---|
| Controller | HTTP mapping, validation annotations, authorization annotations, DTOs | Contain business rules, touch repositories directly |
| Application service | Orchestration, transactions, authorization scope checks, events | Contain SQL or Excel parsing |
| Domain | Entities, value objects, calculation functions, invariants | Depend on Spring web or POI |
| Repository | Persistence queries, projections | Contain academic rules |
| Mapper | Entity ↔ DTO | Contain logic beyond mapping |

**Example flow — save marks**

```text
PUT /api/assessments/{id}/marks
  → MarksController (auth, bean validation, idempotency header)
  → MarksService.save(assessmentId, request, actor)
      → authorization: faculty owns course; assessment unlocked
      → validation: question belongs to assessment; mark ≤ max; status exclusivity
      → repository: upsert marks (transaction)
      → audit: record changed cells
      → event: results stale
  → 200 with saved marks + version
```

---

## 5. Authentication and Authorization

### 5.1 Authentication

| Concern | Design |
|---|---|
| Credential login | Username/email + password; Argon2id or bcrypt (`[PENDING]` algorithm) |
| Institutional SSO | OIDC/SAML if available (`[PENDING OQ-17]`) |
| Session | Secure httpOnly cookie **or** access token + rotating refresh (`[PENDING]`) |
| MFA | TOTP/WebAuthn optional (`[PENDING]`) |
| Password reset | Single-use, time-limited token; no account enumeration |
| Lockout/rate limit | Per-account + per-IP with exponential backoff |
| Logout | Invalidate session/refresh; audit |

### 5.2 Authorization

- Spring Security filter chain authenticates; a `PermissionService` resolves role + scope.
- Controllers declare coarse permissions; application services enforce **resource ownership**.
- `CourseAccessGuard.assertFaculty(courseId, actor)` for every course-scoped request.
- `DepartmentAccessGuard` for HOD routes.
- `SelfAccessGuard` for student routes.
- Deny by default: an endpoint without an explicit permission declaration fails startup/tests.
- Return `404` where revealing existence would leak data (student records), otherwise `403`.

```java
@PreAuthorize("hasRole('COURSE_FACULTY')")
public MarksResponse saveMarks(UUID assessmentId, SaveMarksRequest request, Actor actor) {
    Assessment assessment = assessmentRepository.get(assessmentId);
    accessGuard.assertFacultyOwnsCourse(actor, assessment.getCourseId());
    assessmentState.assertEditable(assessment);
    ...
}
```

### 5.3 Permission Model

- Permissions are constants (`course:read`, `marks:write`, …) grouped by module.
- Role→permission mappings are seeded, not hard-coded in controllers.
- Scope checks are separate from permission checks.
- Role/scope changes invalidate cached authorization for the user.

---

## 6. Business Logic and Services

| Service area | Key invariants |
|---|---|
| Institution | Unique codes; valid date ranges; one active year; no deletion with dependants |
| Users | Unique identity; at least one role; last-admin protection; scope required |
| Courses | Offering uniqueness; at least one primary faculty before publish; CO code uniqueness |
| Roster | USN normalization/unique; transactional imports; no silent deletion |
| Assessments | Valid question tree; max marks > 0; choice groups valid; immutable after lock |
| Marks | Range/status validation; unique student+assessment+question; conflict detection |
| Attendance | `0 ≤ attended ≤ conducted`; percentage derived |
| Configuration | Weights total 100 where applicable; thresholds ordered; versioned and approved |
| Calculation | Deterministic; versioned; traceable; immutable runs |
| Survey | Window enforcement; one response; anonymity preserved |
| Action plan | Gap units; required fields; separation of duties on review |
| Reporting | Snapshot-based; metadata/version; no stale data |

**Domain events (proposed):** `MarksChanged`, `AssessmentLocked`, `MappingChanged`, `SurveyClosed`, `PolicyActivated`, `CalculationCompleted`, `ActionPlanSubmitted`, `ReviewDecided`. Used for stale-marking, notifications, and audit. Implement with Spring `ApplicationEventPublisher` initially; an outbox is optional later.

---

## 7. Validation Strategy

| Level | Tool | Examples |
|---|---|---|
| Transport | Bean Validation on DTOs | `@NotNull`, `@Size`, `@Min`, `@Max`, `@Pattern` |
| Domain | Explicit invariant methods | attended ≤ conducted; weights sum to 100; code uniqueness |
| Database | Constraints | FKs, unique keys, check constraints |
| Cross-entity | Service validation | Question belongs to assessment; CO belongs to course; student enrolled |
| Import | Dedicated validator | Row-level errors/warnings with sheet/row/column |

- Validation messages are stable codes plus human text.
- Never rely on client validation.
- Collect all field errors in one response where practical.
- Reject unknown JSON properties to catch typos (`FAIL_ON_UNKNOWN_PROPERTIES`).

---

## 8. Error Handling

- One `@RestControllerAdvice` maps exceptions to the standard envelope.
- Domain exceptions: `ValidationException`, `NotFoundException`, `ConflictException`, `ForbiddenException`, `PolicyException`, `ImportException`, `CalculationException`.
- HTTP mapping:

| Exception | Status |
|---|---|
| Validation | `400` |
| Not found | `404` |
| Unauthorized | `401` |
| Forbidden | `403` |
| State conflict / optimistic lock | `409` |
| Business rule / unprocessable | `422` |
| Rate limit | `429` |
| Unexpected | `500` |

- Error envelope: `timestamp`, `status`, `code`, `message`, `details[]`, `correlationId`, `path`.
- Log server errors with stack trace + correlation ID; never return stack traces.
- Failed transactions roll back; no partial writes.
- Do not log student PII (mask USN where necessary).

---

## 9. Database Access and Transactions

- Spring Data JPA for CRUD; explicit JPQL/native queries for complex reads.
- No lazy loading in controllers; use projections/DTOs for list endpoints.
- Pagination on every list query; cap page size.
- Optimistic locking via `@Version` or a row version column for marks/config.
- Transaction boundaries:
  - Roster/marks/mapping import: **one transaction** per confirmed import.
  - Marks save: one transaction; audit within it or via a guaranteed event handler.
  - Calculation: compute outside the transaction, persist run + results atomically.
  - Report snapshot: persist metadata + payload atomically; file write is idempotent.
- Read-only transactions for dashboards.
- Migrations are forward-only; destructive changes require a staged plan.
- Index every FK and frequent filter column (see `09`).

---

## 10. Calculation Engine Integration

- `calculation` is a pure Java module: input records → output records.
- It receives a resolved policy snapshot (thresholds, weights, targets, rounding) — never reads global state.
- `CalculationRunService` orchestrates: load inputs → invoke engine → persist run/results/trace atomically → mark assessment calculated → publish event.
- Every run stores: policy version, input snapshot references, output, trace, actor, timestamps.
- Runs are immutable; recalculation creates a new run and supersedes the prior one.
- Failures preserve the last successful run and expose an actionable error.
- Detailed formulas: [11 — Calculation Logic](11-CALCULATION-LOGIC.md).

```java
public interface CalculationEngine {
    CalculationResult calculate(CalculationInput input, CalculationPolicy policy);
}
```

**Do not** call Excel/POI from this module. **Do not** read configuration ad hoc inside formulas.

---

## 11. Background Jobs

| Job | Trigger | Idempotency |
|---|---|---|
| Roster import | Confirmed upload | `Idempotency-Key` + file checksum |
| Marks import | Confirmed upload | `Idempotency-Key` + assessment ID |
| Calculation | Manual/queued | Run ID; same inputs + policy should yield same result |
| Report export | User request | Export job ID |
| Notification dispatch | Event | Event ID |
| Backup/retention | Schedule | Job date |

**Design**

- A `jobs` table records type, status, progress, payload reference, attempts, errors, timestamps.
- Workers poll with `SELECT … FOR UPDATE SKIP LOCKED` or a queue; scale horizontally.
- Retries are bounded and only for transient/idempotent failures.
- Job status API returns `QUEUED | RUNNING | SUCCEEDED | FAILED | CANCELLED`.
- Progress is reported for large imports/exports.
- Jobs must survive API restart (persisted state).
- No unbounded in-memory work.

---

## 12. Excel Import/Export

### 12.1 Import Pipeline

```mermaid
flowchart LR
    U["Upload"] --> S["Store file<br/>+ metadata"]
    S --> I["Identify sheet/layout"]
    I --> M["Map columns"]
    M --> P["Preview + validate"]
    P -->|errors| E["Error report"]
    P -->|valid| C["User confirms"]
    C --> T["Transactional import"]
    T --> J["Calculation job"]
    J --> R["Import summary"]
```

**Rules (spec §9)**

- Apache POI `WorkbookFactory` for XLS/XLSX detection; `DataFormatter` for readable values.
- Do not trust sheet dimensions as record counts.
- Handle formula cells by cached value; reject if no usable value.
- Reject macros/unsupported layouts.
- Validate USNs, duplicates, unknown students, numeric ranges, mappings, max marks.
- Store source metadata and preview; allow error-report download.
- Import is all-or-nothing.
- Never use `FormulaEvaluator` as the authoritative engine.

### 12.2 Export

- Generate from an approved calculation snapshot.
- Add metadata: course, term, generated timestamp, policy version, page numbering.
- Sanitize formula-like text in CSV/XLSX.
- Stream large workbooks.
- Store export in object storage; return a time-limited link.

---

## 13. Audit Logging

- Central `AuditService.record(event)` called by services on material mutations.
- Capture: actor, action, entity type/id, before/after (JSON diff), reason, IP, user agent, correlation ID, timestamp.
- Never log passwords, tokens, or full student records.
- Audit writes must not silently fail for critical operations; use the same transaction where feasible or a reliable outbox.
- Query API is scoped by role.
- Audit records are immutable; no update/delete endpoints.

**Audited actions (minimum):** login/logout/failures, user/role/scope changes, course/CO changes, faculty assignment, roster add/remove, assessment structure, mapping, marks, attendance, lock/unlock, policy/config change, import/export, calculation run, report generation, survey publish/close, action-plan submit/review, backup/restore.

---

## 14. Notifications

- In-app notifications persisted per user; read/unread state.
- Email optional and configurable; provider abstraction.
- Triggered by domain events (review decisions, missing data, job completion).
- No PII in email subject/body beyond what the recipient is authorized to see.
- Deduplicate repeated alerts.

---

## 15. Security Controls

| Control | Implementation |
|---|---|
| Transport | TLS terminated at proxy; HSTS |
| Headers | CSP, X-Content-Type-Options, frame-ancestors, referrer policy |
| CORS | Explicit allowed origins; credentials only for approved origins |
| CSRF | Required if cookie-based auth; token or SameSite strategy |
| SQL injection | Parameterized queries/JPA; no string-concatenated SQL |
| Mass assignment | Explicit DTOs; no entity binding from request |
| File upload | Type/size allowlist; content validation; malware scan; storage outside web root |
| Formula injection | Sanitize exports |
| Rate limiting | Auth and expensive endpoints |
| Secrets | Env/secret manager; no defaults in code |
| PII | Minimize, mask logs, encrypt at rest |
| Dependency | SCA/container scan in CI |
| Error leakage | Generic 500; correlation ID only |
| Audit | Immutable trail |

---

## 16. Observability

- Structured JSON logs with `correlationId`, `userId` (non-PII), `route`, `duration`, `status`.
- Metrics: request latency, error rate, job duration/failures, calculation duration, import sizes, DB pool.
- Health: `/actuator/health` (DB, storage, job worker) — `[PROPOSED]` path.
- Traces: optional OpenTelemetry.
- Alerts: job failures, error-rate threshold, disk/storage, backup failure.
- No student data in logs/metrics labels.

---

## 17. Backend Testing

| Level | Tool | Scope |
|---|---|---|
| Unit | JUnit 5 + AssertJ | Calculation engine, validators, domain invariants |
| Slice | `@WebMvcTest` | Controllers, validation, error envelope, security |
| Integration | `@SpringBootTest` + Testcontainers | Repositories, transactions, imports, jobs |
| Contract | OpenAPI validation | Request/response schema |
| Architecture | ArchUnit | Module boundaries, no cyclic deps |
| Security | Authorization matrix tests | Every role/scope |
| Performance | Load tests (later) | Marks save, calculation, export |

Calculation tests are the highest priority and must run without Spring. See [12 — Testing Strategy](12-TESTING-STRATEGY.md).

---

## 18. Configuration Management

- Environment-based config (`application.yml` + env vars); profiles for local/test/staging/prod.
- No secrets in the repository.
- Policy values live in the database and are versioned; they are **not** Spring properties.
- Feature flags optional; must be audited when toggled.
- Timezone: store UTC; institution timezone for display.
- File storage paths/buckets via config.

---

## 19. Open Decisions

| ID | Decision | Impact |
|---|---|---|
| BD-01 | Session cookie vs JWT | Security, CSRF, scalability |
| BD-02 | Argon2id vs bcrypt | Password hashing |
| BD-03 | SSO protocol requirement (OQ-17) | Auth module |
| BD-04 | Job queue technology | Jobs module |
| BD-05 | Object storage provider | Storage module |
| BD-06 | PDF library (licence) | Reporting |
| BD-07 | JPA vs jOOQ for complex reads | Data access |
| BD-08 | Outbox/eventing approach | Audit/notifications reliability |
| BD-09 | Multi-institution operation | Tenancy filters |
| BD-10 | Report rendering (server HTML vs PDF template) | Reporting architecture |

---

## 20. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial backend architecture. |
