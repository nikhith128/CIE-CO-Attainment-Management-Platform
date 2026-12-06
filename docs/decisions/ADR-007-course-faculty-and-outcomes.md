# ADR-007 — Course detail, faculty assignment and configurable course outcomes

> **Status:** Accepted for the Member 1 foundation phase.
> **Date:** 2026-12-07
> **Deciders:** Member 1 (Foundation and Security)
> **Requirements:** `FR-COURSE-001`–`004`, `NFR-SEC-002`
> **Related:** [03 Roles](../03-USER-ROLES-AND-PERMISSIONS.md) · [09 Database](../09-DATABASE-SCHEMA.md) · [10 API](../10-API-DOCUMENTATION.md) · [ADR-001](ADR-001-member1-provisional-schema.md) · [ADR-006](ADR-006-academic-setup-apis.md)

---

## 1. Context

Step 7 adds the course-level setup endpoints:

- `GET /api/courses/{courseId}` and `PATCH /api/courses/{courseId}`
- `GET/POST /api/courses/{courseId}/faculty` and `DELETE /api/courses/{courseId}/faculty/{userId}`
- `GET/POST /api/courses/{courseId}/cos` and `PUT /api/courses/{courseId}/cos/reorder`

Three design details needed explicit choices against the provisional schema (`V2`–`V4`, `ADR-001`) and open item `OQ-03` (5 vs 6 COs).

## 2. Decision

1. **Active `course_faculty` rows feed authorization (`ADR-001` A07).**
   `JdbcUserRoleGrantRepository.findActiveGrants(userId)` queries the `UNION` of `user_role` grants and active `course_faculty` assignments (for `ACTIVE` non-deleted users and non-deleted courses), emitting a `COURSE_FACULTY` grant at `COURSE` scope (when `section_id IS NULL`) or `SECTION` scope (when `section_id IS NOT NULL`). Assigning or soft-deleting a faculty row therefore takes effect on the next HTTP request without duplicating grants into `user_role`.
2. **Department HOD read access alongside assigned faculty (`requireAnyCourseRead`).**
   Course-level reads (`GET /api/courses/{courseId}`, `.../faculty`, `.../cos`) accept either `course:read:course` (for `SYSTEM_ADMIN` or assigned `COURSE_FACULTY`) or `course:read:department` (for `HOD_REVIEWER` of the owning department), while mutations require `course:update:course` (denied for `HOD_REVIEWER`, `STUDENT`, and unassigned faculty).
3. **Configurable CO count (`OQ-03`, `ADR-001` A09).**
   `CourseOutcomeService` enforces only the schema bounds (`coNumber` in `1..20`, `targetValue` in `0.00..100.00`) and uniqueness per course (`co_code`, `co_number`). No default of 5 or 6 COs is assumed or enforced.
4. **Collision-free CO reorder inside `ck_course_outcomes_number` (`1..20`).**
   `V3__courses_students.sql` enforces `CHECK (co_number BETWEEN 1 AND 20)` and non-deferrable unique indexes `uq_course_outcomes_code` and `uq_course_outcomes_number`. Reordering swaps `co_code` through temporary `__TMP_<uuid>` tokens and breaks `co_number` permutation cycles through a free slot in `1..20`, avoiding schema changes to `V3`. If all 20 slots are occupied and a permutation cycle is requested, the endpoint returns `409 CONFLICT` cleanly.
5. **Hierarchy and cross-department validation on faculty assignment (`ADR-001` A14).**
   `CourseFacultyService.assign` rejects inactive users (`400`), cross-institution users/years/semesters/sections (`404`), semesters outside the academic year (`400`), and sections outside the course's department/year/semester (`400`).

## 3. Consequences

- Assigning a faculty member immediately grants course-scoped access; removing them via `DELETE` immediately revokes it and writes a `SOFT_DELETE` audit record.
- Both `CourseOutcomeService` (`AuditService`) and the database trigger on `course_outcomes` (`V4`) record CO changes (`ADR-001` A11).
- Still open: whether CO count changes after mappings/assessments exist require additional migration/confirmation rules (`FR-COURSE-004`, `OQ-03`).
