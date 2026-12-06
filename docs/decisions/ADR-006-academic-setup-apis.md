# ADR-006 — Academic setup APIs and course catalogue boundary

> **Status:** Accepted for the Member 1 foundation phase.
> **Date:** 2026-12-07
> **Deciders:** Member 1 (Foundation and Security)
> **Requirements:** `FR-ADMIN-001`–`004`, `FR-COURSE-001`, `NFR-SEC-002`
> **Related:** [09 Database Schema](../09-DATABASE-SCHEMA.md) · [10 API Documentation](../10-API-DOCUMENTATION.md) · [ADR-001](ADR-001-member1-provisional-schema.md) · [ADR-005](ADR-005-rbac-and-scope-enforcement.md)

---

## 1. Context

Step 6 introduces the first group of setup endpoints:

- `GET/POST /api/departments`
- `GET/POST /api/academic-years`
- `GET/POST /api/semesters`
- `GET/POST /api/sections`
- `GET/POST /api/courses`

Two design choices were required to keep the implementation aligned with the provisional SQL schema (`V2`–`V3`) and the RBAC rules from `ADR-005`.

## 2. Decision

1. **Catalogue course model (`POST /api/courses`).**
   In `V3__courses_students.sql`, `courses` is a department-owned catalogue table (`department_id`, `course_code`, `course_name`, `credits`, `course_type`, `expected_co_count`). Academic year, semester and section live on the delivery/assignment tables (`course_faculty`, `enrollments`, `assessments`), not on `courses`. `CreateCourseRequest` and `CourseResponse` follow the provisional schema directly (unknown JSON properties such as `academicYearId` are rejected with `400 UNKNOWN_PROPERTY`), rather than mirroring the illustrative `docs/10` snippet.
2. **Configurable CO count (`expectedCoCount`).**
   Because `OQ-03` (5 vs 6 COs) is unresolved, `expectedCoCount` on `courses` is optional (`1..20`, `null` allowed) and never defaults to 5 or 6. Actual CO rows (`course_outcomes`) are managed in Step 7.
3. **Institution scoping from the caller, never from the payload.**
   Every setup service reads `institutionId` and `actorId` from `AuthorizationService`. Foreign-key parents (`departmentId`, `academicYearId`, `semesterId`) are verified inside the caller's institution; a cross-institution or missing parent returns `404 RESOURCE_NOT_FOUND` so existence across institutions is not leaked.
4. **Two-stage authorization + method-security error mapping.**
   Controllers carry coarse `@PreAuthorize("hasAuthority('...')")` annotations, and services enforce `AuthorizationService.require(...)` / `requireInstitution(...)`. `GlobalExceptionHandler` explicitly maps Spring Security's `AccessDeniedException` (thrown from controller AOP before `ExceptionTranslationFilter`) to `403 AUTH_FORBIDDEN` in the standard `ApiError` envelope.
5. **SQL sort allow-listing (`SqlSort`) and input normalization (`TextNormalizer`).**
   `PageRequestFactory` validates request sort fields against an endpoint allow-list and appends `id,asc` as a tiebreaker. `SqlSort` maps only allow-listed property names to explicit SQL column expressions and throws `IllegalArgumentException` on any unmapped property. `TextNormalizer` trims strings and upper-cases codes to match `ck_*_code` database constraints.
6. **Transactional audit trail.**
   Every `create` runs inside `@Transactional` and writes `AuditService.recordCreate(...)` with the entity's post-insert snapshot.

## 3. Consequences

- Course-offering assignment (`course_faculty`) and course outcomes (`course_outcomes`) remain cleanly separated into Step 7.
- Every list endpoint is deterministic, institution-scoped, and safe against arbitrary `ORDER BY` injection.
- Step 6 introduces no new Flyway migrations (`V1`–`V12` remain unchanged and still pending execution against PostgreSQL in Step 9).
