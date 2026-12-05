# 10 — API Documentation

> **Document ID:** DOC-10
> **Status:** Baseline v1.0 — 2026-12-06. **Every endpoint in this document is `[PROPOSED]`** unless marked `[CONFIRMED — SPEC]`.
> **Sources:** Official specification §19 (REST API list), §20 (calculation pipeline), §21 (security); backend modules in `08`; permissions in `03`.
> **Machine-readable contract:** `docs/api/openapi.yaml` (to be authored in Phase 1; does not exist yet).
> **Related:** [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)

---

## 1. Status and Scope

| Item | Status |
|---|---|
| Base path `/api` | `[CONFIRMED — SPEC §19]` |
| URL versioning `/api/v1` | `[PROPOSED]` — do not mix with `/api`; choose one before coding |
| Resource list (auth, setup, assessments, calculations, reports, survey, action plan) | `[CONFIRMED — SPEC §19]` |
| Exact payload shapes, field names, query parameters | `[PROPOSED]` |
| Pagination, error envelope, idempotency, correlation ID | `[PROPOSED]` (spec requires the behaviour, not the exact syntax) |
| Additional endpoints not in the spec (users, mappings, imports, audit, config) | `[PROPOSED]` — required to implement the confirmed workflows |

> The spec lists representative endpoints, not an exhaustive contract. Endpoints marked `[+]` are additions needed to satisfy confirmed requirements; they do not introduce new academic rules.

---

## 2. Conventions

### 2.1 Transport and encoding

| Rule | Value |
|---|---|
| Protocol | HTTPS only (TLS 1.2+) |
| Content type | `application/json; charset=utf-8` |
| Uploads | `multipart/form-data` |
| Downloads | Streamed; `Content-Disposition: attachment` |
| Time format | ISO-8601 UTC (`2026-12-06T10:15:30Z`) |
| Date format | ISO-8601 date (`2026-12-06`) |
| Field naming | `camelCase` in JSON |
| Nulls | Explicit `null` for empty optional fields; omitted fields are not written on `PATCH` |
| Unknown request properties | Rejected with `400` (`FAIL_ON_UNKNOWN_PROPERTIES`) |

### 2.2 Authentication

- All endpoints require authentication **except** `POST /api/auth/login`, `POST /api/auth/password-reset/request`, `POST /api/auth/password-reset/confirm`, and `GET /api/health`.
- Credentials: secure session cookie **or** `Authorization: Bearer <token>` — `[PENDING BD-01]`.
- Authorization is enforced server-side on every resource, not only in the UI.
- Denied access returns `403`; where revealing existence would leak data (student records), return `404`.

### 2.3 Required headers

| Header | Direction | Purpose |
|---|---|---|
| `Authorization` | request | Bearer token (if token auth) |
| `X-Correlation-Id` | request/response | Client-supplied or generated; echoed back and logged |
| `Idempotency-Key` | request | Required for imports, exports, calculation triggers, mark saves |
| `If-Match` | request | Optimistic concurrency using resource `version` |
| `ETag` | response | Current resource version |
| `X-Request-Id` | response | Server request identifier |

### 2.4 Standard response metadata

Every single-resource response includes:

```json
{
  "data": { },
  "meta": {
    "correlationId": "5f0c2a1e-7b3d-4f7a-9a1b-2c3d4e5f6a7b",
    "timestamp": "2026-12-06T10:15:30Z",
    "version": 3
  }
}
```

Collection responses use `data` + `page` (see §4). Errors use the envelope in §3 and never include `data`.

---

## 3. Error Model

### 3.1 Error envelope

```json
{
  "timestamp": "2026-12-06T10:15:30Z",
  "status": 422,
  "code": "MARKS_EXCEEDS_MAX",
  "message": "One or more marks exceed the question maximum.",
  "details": [
    { "field": "marks[3].obtainedMarks", "code": "EXCEEDS_MAX", "message": "Maximum is 10.", "rejectedValue": 12 }
  ],
  "correlationId": "5f0c2a1e-7b3d-4f7a-9a1b-2c3d4e5f6a7b",
  "path": "/api/assessments/8c1e.../marks"
}
```

| Field | Meaning |
|---|---|
| `timestamp` | UTC instant |
| `status` | HTTP status code |
| `code` | Stable machine-readable code (never localised) |
| `message` | Safe human-readable summary |
| `details[]` | Optional field/row errors; includes import sheet/row/column where applicable |
| `correlationId` | Trace identifier returned to the user |
| `path` | Request path |

### 3.2 HTTP status usage

| Status | Used for |
|---|---|
| `200 OK` | Successful read/update |
| `201 Created` | Resource created; `Location` header set |
| `202 Accepted` | Async job started; returns job resource |
| `204 No Content` | Successful delete/logout with no body |
| `400 Bad Request` | Malformed JSON, validation failure, unknown property |
| `401 Unauthorized` | Missing/invalid credentials or expired session |
| `403 Forbidden` | Authenticated but not permitted (non-sensitive resources) |
| `404 Not Found` | Missing resource, or concealed existence |
| `409 Conflict` | State conflict, duplicate key, optimistic lock, already submitted |
| `410 Gone` | Expired download link |
| `413 Payload Too Large` | Upload exceeds size limit |
| `415 Unsupported Media Type` | Wrong content type / unsupported workbook |
| `422 Unprocessable Entity` | Business rule violation (e.g., weights do not total 100) |
| `429 Too Many Requests` | Rate limit; includes `Retry-After` |
| `500 Internal Server Error` | Unexpected failure; generic message + correlation ID |
| `503 Service Unavailable` | Dependency down or maintenance |

### 3.3 Error code catalogue (representative)

| Area | Codes |
|---|---|
| Auth | `AUTH_INVALID_CREDENTIALS`, `AUTH_SESSION_EXPIRED`, `AUTH_ACCOUNT_LOCKED`, `AUTH_MFA_REQUIRED`, `AUTH_FORBIDDEN` |
| Validation | `VALIDATION_FAILED`, `INVALID_FORMAT`, `REQUIRED_FIELD_MISSING`, `UNKNOWN_PROPERTY` |
| Roster | `ROSTER_DUPLICATE_USN`, `ROSTER_UNKNOWN_STUDENT`, `ROSTER_MISMATCH`, `ROSTER_EMPTY` |
| Marks | `MARKS_EXCEEDS_MAX`, `MARKS_NEGATIVE`, `MARKS_DUPLICATE`, `MARKS_STATUS_INVALID`, `MARKS_ASSESSMENT_LOCKED`, `MARKS_QUESTION_NOT_IN_ASSESSMENT` |
| Assessment | `ASSESSMENT_NOT_EDITABLE`, `QUESTION_LABEL_DUPLICATE`, `CHOICE_GROUP_INVALID`, `MAX_MARKS_INVALID` |
| Mapping | `CO_NOT_IN_COURSE`, `MAPPING_STRENGTH_INVALID`, `MAPPING_DUPLICATE`, `MAPPING_INCOMPLETE` |
| Calculation | `CALCULATION_ALREADY_RUNNING`, `CALCULATION_INPUT_STALE`, `CALCULATION_POLICY_INVALID`, `CALCULATION_FAILED`, `CALCULATION_DIVIDE_BY_ZERO_GUARDED` |
| Survey | `SURVEY_CLOSED`, `SURVEY_DUPLICATE_RESPONSE`, `SURVEY_QUESTION_INVALID`, `SURVEY_NOT_PUBLISHED` |
| Action plan | `ACTION_PLAN_STATE_INVALID`, `ACTION_PLAN_SELF_REVIEW_FORBIDDEN`, `ACTION_PLAN_TARGET_MISSING` |
| Import/export | `IMPORT_UNSUPPORTED_LAYOUT`, `IMPORT_FORMULA_WITHOUT_CACHED_VALUE`, `IMPORT_ROLLBACK`, `EXPORT_JOB_FAILED`, `EXPORT_LINK_EXPIRED` |
| Policy/config | `POLICY_WEIGHTS_INVALID`, `POLICY_THRESHOLDS_UNORDERED`, `POLICY_ALREADY_ACTIVE`, `POLICY_IN_USE` |
| Generic | `RESOURCE_NOT_FOUND`, `CONFLICT`, `RATE_LIMITED`, `INTERNAL_ERROR` |

---

## 4. Pagination, Filtering, Sorting

### 4.1 Request

```http
GET /api/courses?page=0&size=25&sort=code,asc&academicYearId=...&departmentId=...&status=ACTIVE
```

| Parameter | Default | Rules |
|---|---|---|
| `page` | `0` | Zero-based; `≥ 0` |
| `size` | `25` | `1–100`; values above 100 are rejected or clamped (choose one and test) |
| `sort` | resource default | `field,asc\|desc`; allow-listed fields only |
| Filters | none | Explicit named parameters; never raw SQL/JSONPath fragments |

### 4.2 Response

```json
{
  "data": [ ],
  "page": {
    "page": 0,
    "size": 25,
    "totalElements": 57,
    "totalPages": 3,
    "first": true,
    "last": false
  },
  "meta": { "correlationId": "...", "timestamp": "2026-12-06T10:15:30Z" }
}
```

- Stable default sort is mandatory (e.g., `createdAt,desc` + `id,asc` tiebreaker) so pages do not shift.
- Cursor pagination is optional for very large audit/export lists `[OPTIONAL]`.

---

## 5. Idempotency and Concurrency

### 5.1 Idempotency

Required on: `POST` imports, exports, calculation triggers, bulk mark saves.

- Client sends `Idempotency-Key: <uuid>`.
- Same key + same actor + same endpoint returns the original response (including job ID) without repeating the side effect.
- Keys are retained for at least 24 hours (configurable).
- A key reused with a different payload returns `409 IDEMPOTENCY_KEY_REUSED`.
- Server also stores file checksum for imports to catch accidental duplicates.

### 5.2 Optimistic concurrency

- Mutable aggregates (`marks`, `mappings`, `policy`, `action_plans`, `assessments`) expose `version`.
- `PUT`/`PATCH` requires `If-Match: "<version>"` or body `version`.
- Mismatch → `409 CONFLICT` with the current version and a safe diff summary.
- Locked/published records reject writes with `409 MARKS_ASSESSMENT_LOCKED` until an audited unlock.

### 5.3 Rate limiting

| Scope | Suggested limit `[PROPOSED]` |
|---|---|
| Login | 5 attempts / 15 min per account + per IP, exponential backoff |
| Password reset | 3 / hour per account |
| General authenticated | 600 requests / min / user |
| Imports/exports | 10 concurrent jobs / institution |
| Calculation triggers | 1 running run / course; extra returns `409` |

Return `429` with `Retry-After`.

---

## 6. Endpoint Catalogue

> Permission strings follow `03` §7 (`resource:action:scope`). `—` means authenticated only with self-scope.

### 6.1 Authentication and identity

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| POST | `/api/auth/login` | Credential login | public | `[CONFIRMED — SPEC]` |
| POST | `/api/auth/logout` | End session | authenticated | `[CONFIRMED — SPEC]` |
| GET | `/api/me` | Current user, roles, scopes | authenticated | `[CONFIRMED — SPEC]` |
| POST | `/api/auth/password-reset/request` | Request reset token | public | `[PROPOSED]` |
| POST | `/api/auth/password-reset/confirm` | Complete reset | public (token) | `[PROPOSED]` |
| POST | `/api/auth/change-password` | Change own password | authenticated | `[PROPOSED]` |
| GET | `/api/users` | List users | `user:manage:institution` | `[+]` |
| POST | `/api/users` | Create user | `user:manage:institution` | `[+]` |
| GET | `/api/users/{userId}` | User detail | `user:manage:institution` | `[+]` |
| PATCH | `/api/users/{userId}` | Update user/status | `user:manage:institution` | `[+]` |
| PUT | `/api/users/{userId}/roles` | Replace role/scope grants | `user:manage:institution` | `[+]` |
| POST | `/api/users/{userId}/unlock` | Unlock account | `user:manage:institution` | `[+]` |

**Example — login**

```http
POST /api/auth/login
Content-Type: application/json

{ "username": "faculty@example.edu", "password": "********" }
```

```json
{
  "data": {
    "user": {
      "id": "3f1c...",
      "fullName": "A. Faculty",
      "email": "faculty@example.edu",
      "roles": ["COURSE_FACULTY"],
      "scopes": [{ "type": "COURSE", "id": "8c1e..." }]
    },
    "token": "…",
    "expiresAt": "2026-12-06T18:15:30Z"
  },
  "meta": { "correlationId": "...", "timestamp": "2026-12-06T10:15:30Z" }
}
```

> If cookie-based sessions are chosen, omit `token` and set a `Secure; HttpOnly; SameSite` cookie. `[PENDING BD-01]`

**Example — `/api/me`**

```json
{
  "data": {
    "id": "3f1c...",
    "fullName": "A. Faculty",
    "email": "faculty@example.edu",
    "institutionId": "b2a1...",
    "roles": [{ "code": "COURSE_FACULTY", "scopeType": "COURSE", "scopeId": "8c1e..." }],
    "permissions": ["course:read:course", "marks:write:course", "calculation:run:course"]
  }
}
```

### 6.2 Academic setup

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| GET/POST | `/api/institutions` | Institution settings | `institution:read` / `institution:manage` | `[+]` |
| GET/POST | `/api/departments` | Departments | `department:read` / `department:manage:institution` | `[CONFIRMED — SPEC]` |
| GET/POST | `/api/academic-years` | Academic years | `academic:read` / `config:manage:institution` | `[CONFIRMED — SPEC]` |
| GET/POST | `/api/semesters` | Semesters | `academic:read` / `config:manage:institution` | `[CONFIRMED — SPEC]` |
| GET/POST | `/api/sections` | Sections | `academic:read` / `config:manage:institution` | `[+]` |
| GET/POST | `/api/courses` | Course offerings | `course:read` / `course:create` | `[CONFIRMED — SPEC]` |
| GET/PATCH | `/api/courses/{courseId}` | Course detail/update | `course:read:course` / `course:update:course` | `[+]` |
| GET/POST | `/api/courses/{courseId}/cos` | Course outcomes | `course:read:course` / `course:update:course` | `[CONFIRMED — SPEC]` |
| PUT | `/api/courses/{courseId}/cos/reorder` | Reorder/recode COs | `course:update:course` | `[+]` |
| GET/POST | `/api/courses/{courseId}/faculty` | Faculty assignment | `course:read:course` / `course:update:course` | `[+]` |
| DELETE | `/api/courses/{courseId}/faculty/{userId}` | Remove faculty | `course:update:course` | `[+]` |
| GET/POST | `/api/courses/{courseId}/students` | Roster | `roster:read:course` / `roster:write:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/courses/{courseId}/students/import` | Roster import | `roster:write:course` | `[+]` |
| GET/POST | `/api/program-outcomes` | PO definitions | `config:read` / `config:manage:institution` | `[+]` |
| GET/POST | `/api/program-specific-outcomes` | PSO definitions | `config:read` / `config:manage:institution` | `[+]` |

**Example — create course**

```http
POST /api/courses
If-Match: not required on create
Content-Type: application/json

{
  "institutionId": "b2a1...",
  "departmentId": "d4c2...",
  "academicYearId": "a1...",
  "semesterId": "s5...",
  "sectionId": "sec-a...",
  "code": "1BCS302",
  "title": "Object Oriented Programming with Java",
  "credits": 4.0
}
```

```json
{
  "data": {
    "id": "8c1e...",
    "code": "1BCS302",
    "title": "Object Oriented Programming with Java",
    "status": "DRAFT",
    "coCount": null,
    "version": 1
  },
  "meta": { "correlationId": "...", "timestamp": "..." }
}
```

**Example — create CO**

```json
{
  "code": "CO1",
  "description": "Explain object-oriented programming constructs.",
  "displayOrder": 1
}
```

> `coCount` is not defaulted to 6. It remains `null` until COs exist or an approved configuration sets it (`[PENDING OQ-03]`).

### 6.3 Assessments and questions

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| GET/POST | `/api/courses/{courseId}/assessments` | List/create assessments | `assessment:read:course` / `assessment:manage:course` | `[CONFIRMED — SPEC]` |
| GET/PUT | `/api/assessments/{assessmentId}` | Assessment detail/update | `assessment:read:course` / `assessment:manage:course` | `[CONFIRMED — SPEC]` |
| DELETE | `/api/assessments/{assessmentId}` | Delete draft | `assessment:manage:course` | `[+]` |
| GET/POST | `/api/assessments/{assessmentId}/questions` | Questions | `assessment:read:course` / `assessment:manage:course` | `[CONFIRMED — SPEC]` |
| PUT | `/api/assessments/{assessmentId}/questions/{questionId}` | Update question | `assessment:manage:course` | `[+]` |
| DELETE | `/api/assessments/{assessmentId}/questions/{questionId}` | Delete question | `assessment:manage:course` | `[+]` |
| GET/PUT | `/api/assessments/{assessmentId}/choice-groups` | Best-of/custom groups | `assessment:read:course` / `assessment:manage:course` | `[+]` |
| GET/PUT | `/api/assessments/{assessmentId}/co-mappings` | Question→CO mapping | `assessment:read:course` / `assessment:manage:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/assessments/{assessmentId}/publish` | Publish assessment | `assessment:publish:course` | `[+]` |
| POST | `/api/assessments/{assessmentId}/submit` | Submit for review | `assessment:submit:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/assessments/{assessmentId}/lock` | Lock assessment | `assessment:lock:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/assessments/{assessmentId}/unlock` | Audited unlock | `marks:unlock:course` | `[+]` |
| GET/POST | `/api/assessment-templates` | Reusable templates | `config:read` / `assessment:manage:course` | `[+]` |

**Example — assessment structure**

```json
{
  "type": "CIE_I",
  "name": "CIE-I Theory",
  "assessmentDate": "2026-09-15",
  "maxMarks": 50,
  "weight": null,
  "choiceRule": "BEST_OF",
  "questions": [
    {
      "label": "1a",
      "sequence": 1,
      "maxMarks": 5,
      "choiceGroup": "G1",
      "optionKey": "OPTION_A",
      "coCodes": ["CO1"]
    }
  ]
}
```

> The exact CIE-I/II/III bundles are **templates**, configurable per course, not universal hard-coded rules (spec §10).

### 6.4 Marks and attendance

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| GET/PUT | `/api/assessments/{assessmentId}/marks` | Read/save marks | `marks:read:course` / `marks:write:course` | `[CONFIRMED — SPEC]` |
| PATCH | `/api/assessments/{assessmentId}/marks` | Partial save | `marks:write:course` | `[+]` |
| POST | `/api/assessments/{assessmentId}/import` | Import marks | `marks:write:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/assessments/{assessmentId}/marks/export` | Export current marks | `marks:read:course` | `[+]` |
| GET/PUT | `/api/courses/{courseId}/attendance` | Conducted/attended | `attendance:read:course` / `attendance:write:course` | `[+]` |
| GET/PUT | `/api/courses/{courseId}/co-mappings` | CO→PO/PSO matrix | `mapping:read:course` / `mapping:write:course` | `[+]` |

**Example — bulk save marks**

```http
PUT /api/assessments/8c1e.../marks
If-Match: "4"
Idempotency-Key: 0d1e2f3a-...
Content-Type: application/json

{
  "version": 4,
  "marks": [
    { "studentId": "stu-1", "questionId": "q-1a", "obtainedMarks": 4.5, "status": "ENTERED" },
    { "studentId": "stu-2", "questionId": "q-1a", "obtainedMarks": null, "status": "ABSENT" }
  ]
}
```

```json
{
  "data": {
    "assessmentId": "8c1e...",
    "saved": 2,
    "version": 5,
    "calculationStale": true
  },
  "meta": { "correlationId": "...", "timestamp": "..." }
}
```

**Validation rules**

- `obtainedMarks ≤ question.maxMarks`; `≥ 0`.
- `status=ENTERED` requires a numeric value; `ABSENT|WITHHELD|EXEMPT` require `null`; `ZERO` is `ENTERED` with `0.00`.
- Student must be enrolled; question must belong to the assessment.
- Duplicate `(studentId, questionId)` in one request → `400`.
- Locked assessment → `409`; unlock requires permission + reason + audit.
- Saving marks marks existing results `STALE`; it does not silently recalculate.

**Example — attendance**

```json
{
  "records": [
    { "studentId": "stu-1", "classesConducted": 40, "classesAttended": 36 }
  ],
  "version": 2
}
```

> `classesAttended ≤ classesConducted`; percentage is derived server-side, never accepted from the client.

### 6.5 Calculation and attainment

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| POST | `/api/courses/{courseId}/calculations` | Trigger calculation | `calculation:run:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/courses/{courseId}/calculations` | Run history | `calculation:read:course` | `[+]` |
| GET | `/api/courses/{courseId}/calculations/{runId}` | Run detail/status | `calculation:read:course` | `[+]` |
| GET | `/api/courses/{courseId}/co-attainment` | CO results (current run) | `attainment:read:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/courses/{courseId}/po-attainment` | PO/PSO results | `attainment:read:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/courses/{courseId}/co-attainment/{coId}/drilldown` | Student/question evidence | `attainment:read:course` | `[+]` |
| GET | `/api/students/{studentId}/courses/{courseId}/report` | Student report | `report:read:self` or `report:read:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/courses/{courseId}/dashboard` | Course dashboard | `attainment:read:course` | `[+]` |

**Example — trigger calculation**

```http
POST /api/courses/8c1e.../calculations
Idempotency-Key: 7c9a...
Content-Type: application/json

{ "runType": "FULL", "reason": "MARKS_CHANGED" }
```

```json
{
  "data": {
    "runId": "run-123",
    "status": "QUEUED",
    "policyVersionId": "pol-4",
    "createdAt": "2026-12-06T10:20:00Z"
  },
  "meta": { "correlationId": "...", "timestamp": "..." }
}
```

- Returns `202 Accepted` when queued, `409 CALCULATION_ALREADY_RUNNING` when one is active.
- The run is deterministic for the same inputs + policy; stored `inputHash` allows detection of stale inputs.
- Only one `is_current` successful run per course.

**Example — CO attainment response**

```json
{
  "data": {
    "courseId": "8c1e...",
    "runId": "run-123",
    "policyVersion": "2026-27-v1",
    "calculatedAt": "2026-12-06T10:21:12Z",
    "average": { "formative": 62.5, "summative": 58.0, "direct": 1.6, "indirect": 2.1, "final": 1.65 },
    "cos": [
      {
        "coId": "co-1",
        "code": "CO1",
        "formativePercent": 66.67,
        "formativeLevel": 2,
        "summativePercent": 60.0,
        "summativeLevel": 2,
        "directValue": 2.0,
        "indirectPercent": 72.5,
        "indirectLevel": 3,
        "finalValue": 2.1,
        "targetPercent": 60,
        "gap": 0.0
      }
    ]
  },
  "meta": { "correlationId": "...", "timestamp": "..." }
}
```

> Example numbers are illustrative only; they are **not** approved expected values.

### 6.6 Reports and exports

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| POST | `/api/reports/export` | Start export job | `report:export:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/report-jobs/{jobId}` | Export job status | Job owner / `report:read:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/report-jobs/{jobId}/download` | Time-limited download | Job owner | `[+]` |
| GET | `/api/courses/{courseId}/report-snapshots` | Snapshot history | `report:read:course` | `[+]` |
| POST | `/api/courses/{courseId}/report-snapshots` | Freeze snapshot | `report:export:course` | `[+]` |

**Example — export request**

```json
{
  "reportType": "CO_ATTAINMENT",
  "scopeType": "COURSE",
  "courseId": "8c1e...",
  "format": "XLSX",
  "calculationRunId": "run-123"
}
```

```json
{
  "data": { "jobId": "exp-789", "status": "QUEUED", "format": "XLSX" },
  "meta": { "correlationId": "...", "timestamp": "..." }
}
```

- Exports are generated from an approved calculation snapshot, never by re-running formulas in the UI.
- Reports include course metadata, semester/year, generated timestamp, policy/calculation version, and page numbering (spec §24).
- Formula-like text is sanitized to prevent spreadsheet formula injection.

### 6.7 Course End Survey (CES)

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| POST | `/api/courses/{courseId}/surveys` | Create survey | `survey:manage:course` | `[CONFIRMED — SPEC]` |
| GET/PUT | `/api/surveys/{surveyId}` | Survey definition | `survey:read:course` / `survey:manage:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/surveys/{surveyId}/publish` | Publish/open window | `survey:manage:course` | `[+]` |
| POST | `/api/surveys/{surveyId}/close` | Close survey | `survey:manage:course` | `[+]` |
| POST | `/api/surveys/{surveyId}/responses` | Submit response | `survey:respond:self` | `[CONFIRMED — SPEC]` |
| GET | `/api/surveys/{surveyId}/analytics` | Distribution/percent/levels | `survey:read:course` | `[CONFIRMED — SPEC]` |
| GET | `/api/surveys/{surveyId}/responses/me` | Own submission | `survey:respond:self` | `[+]` |

**Example — submit response**

```json
{
  "answers": [
    { "questionId": "q1", "rating": 3 },
    { "questionId": "q6", "rating": 2 }
  ]
}
```

- One response per respondent (unique token), enforced server-side.
- Closed window → `409 SURVEY_CLOSED`.
- Anonymity: the response is not linkable to the student when `isAnonymous=true`.
- Q6 aggregation rule and CES→CO mapping are `[PENDING OQ-04, OQ-06]`; the API stores the configured rule, it does not assume one.

### 6.8 Action plan

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| GET/POST | `/api/courses/{courseId}/action-plans` | List/create plan | `actionplan:read:course` / `actionplan:write:course` | `[CONFIRMED — SPEC]` |
| GET/PUT | `/api/action-plans/{planId}` | Plan detail/update | `actionplan:read:course` / `actionplan:write:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/action-plans/{planId}/actions` | Add action row | `actionplan:write:course` | `[+]` |
| PUT | `/api/action-plans/{planId}/actions/{actionId}` | Update action | `actionplan:write:course` | `[+]` |
| POST | `/api/action-plans/{planId}/submit` | Submit for review | `actionplan:submit:course` | `[CONFIRMED — SPEC]` |
| POST | `/api/action-plans/{planId}/review` | Approve/return | `review:approve:department` | `[CONFIRMED — SPEC]` |

**Example — review**

```json
{ "decision": "RETURNED", "comments": "Add measurable completion dates for CO3.", "version": 3 }
```

- Reviewer cannot approve their own plan when separation of duties applies.
- AI-drafted observations are stored with `isAiDraft=true` and must be editable; never auto-approved.

### 6.9 Configuration, mapping, audit, jobs

| Method | Path | Purpose | Permission | Status |
|---|---|---|---|---|
| GET/POST | `/api/calculation-policies` | Policy versions | `config:read` / `config:manage:institution` | `[+]` |
| POST | `/api/calculation-policies/{policyId}/activate` | Activate policy | `config:manage:institution` | `[+]` |
| POST | `/api/calculation-policies/{policyId}/impact-preview` | Preview affected courses | `config:read` | `[+]` |
| GET/POST | `/api/co-po-mappings` | CO→PO/PSO mapping | `mapping:read:course` / `mapping:write:course` | `[+]` |
| GET | `/api/audit-logs` | Query audit trail | `audit:read:institution` / `audit:read:department` | `[+]` |
| GET | `/api/notifications` | List own notifications | authenticated (self) | `[+]` |
| POST | `/api/notifications/{notificationId}/read` | Mark one as read | authenticated (self) | `[+]` |
| POST | `/api/notifications/read-all` | Mark all as read | authenticated (self) | `[+]` |
| GET | `/api/jobs` | List jobs | `job:manage:institution` | `[+]` |
| GET | `/api/jobs/{jobId}` | Job status | owner / `job:manage:institution` | `[+]` |
| POST | `/api/jobs/{jobId}/cancel` | Cancel queued job | owner / `job:manage:institution` | `[+]` |
| GET | `/api/health` | Liveness/readiness | public (minimal) | `[+]` |
| GET | `/api/meta` | Version, build, policy summary | authenticated | `[OPTIONAL]` |

> `/api/health` must not expose secrets, database DSNs, or student data. Detailed diagnostics belong behind admin auth.

---

## 7. Async Job Contract

Imports, calculations, and exports may return `202` with a job resource.

```json
{
  "data": {
    "jobId": "exp-789",
    "type": "EXPORT",
    "status": "RUNNING",
    "progress": 42,
    "createdAt": "2026-12-06T10:20:00Z",
    "startedAt": "2026-12-06T10:20:02Z",
    "completedAt": null,
    "result": null,
    "error": null
  }
}
```

| Status | Meaning |
|---|---|
| `QUEUED` | Accepted, not started |
| `RUNNING` | In progress; `progress` 0–100 |
| `SUCCEEDED` | Completed; `result` populated |
| `FAILED` | `error.code` + safe message; partial state rolled back |
| `CANCELLED` | Cancelled before completion |

- Clients poll with backoff or use SSE/WebSocket `[OPTIONAL]`.
- Job results that produce files return a short-lived signed URL, not a public path.
- Retries are bounded; a retried job must be idempotent.

---

## 8. Import Contract

1. `POST /api/courses/{courseId}/students/import` or `POST /api/assessments/{assessmentId}/import` with `multipart/form-data` and `Idempotency-Key`.
2. Server stores the file, returns `importJobId` + `preview` (recognized sheets/columns/row counts).
3. Client reviews warnings/errors; may download an error report.
4. `POST /api/import-jobs/{jobId}/confirm` commits transactionally.
5. Server triggers a calculation job and returns a summary.

**Preview example**

```json
{
  "data": {
    "importJobId": "imp-456",
    "status": "AWAITING_CONFIRMATION",
    "recognized": {
      "sheet": "CIE-I",
      "studentRows": 186,
      "questionColumns": 12,
      "coMappings": 12
    },
    "errors": [],
    "warnings": [
      { "row": 57, "column": "USN", "code": "ROSTER_UNKNOWN_STUDENT", "message": "USN not in course roster." }
    ]
  }
}
```

- Sheet dimensions are never treated as record counts.
- Formula-only cells without a usable cached value are rejected.
- Any error blocks confirmation; the import is all-or-nothing.
- The source file, checksum, uploader, and timestamp are retained.

---

## 9. API Security Checklist

- [ ] Authentication on every endpoint except the documented public list.
- [ ] Permission + scope check on every resource, including nested IDs (IDOR tests).
- [ ] Faculty restricted to assigned courses; HOD to authorized departments; student to self.
- [ ] No student PII in URLs, query strings, or logs.
- [ ] Upload type/size allowlist; content validation; malware scan; storage outside web root.
- [ ] Rate limits on auth and expensive endpoints.
- [ ] CORS allowlist; credentials only for approved origins.
- [ ] CSRF protection if cookie-based auth.
- [ ] Parameterized queries only; no dynamic SQL from query params.
- [ ] Formula-injection sanitization on all exports.
- [ ] Error responses never leak stack traces or internal paths.
- [ ] Correlation ID propagated to logs, jobs, and audit.
- [ ] Locked/published resources immutable except via audited unlock.
- [ ] Signed, expiring download links.
- [ ] OpenAPI contract validated in CI (Phase 1+).

---

## 10. Open API Decisions

| ID | Decision | Impact |
|---|---|---|
| API-01 | `/api` vs `/api/v1` versioning | All routes, clients, docs |
| API-02 | Cookie session vs Bearer token (BD-01) | Auth endpoints, CSRF, CORS |
| API-03 | Error `code` naming registry ownership | Contract stability |
| API-04 | Pagination style for audit/exports | Large-list endpoints |
| API-05 | Polling vs SSE/WebSocket for job progress | Job UX |
| API-06 | Whether student endpoints exist in Phase 1 (OQ-11) | Student scope, auth |
| API-07 | Export formats in first release (XLSX/PDF/CSV) | Reporting module |
| API-08 | Multi-institution routing/tenancy header | Every endpoint |

---

## 11. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial proposed REST contract, conventions, errors, pagination, idempotency, module catalogue, examples. |
| 1.1 | 2026-12-06 | Documentation audit: corrected report-specification citation. |

**Related documents:** [03 Roles](03-USER-ROLES-AND-PERMISSIONS.md) · [08 Backend](08-BACKEND-ARCHITECTURE.md) · [09 Database](09-DATABASE-SCHEMA.md) · [11 Calculations](11-CALCULATION-LOGIC.md) · [12 Testing](12-TESTING-STRATEGY.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)