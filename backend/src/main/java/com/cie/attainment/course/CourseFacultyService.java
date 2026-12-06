package com.cie.attainment.course;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course faculty assignment management.
 *
 * <p>Validates that the course, user, academic year, semester and optional section all belong to
 * the caller's institution and agree on hierarchy (semester inside year; section inside the
 * course's department, year and semester) before inserting or soft-deleting an assignment.</p>
 */
@Service
public class CourseFacultyService {

    static final String ENTITY = "course_faculty";

    private final CourseFacultyRepository assignments;
    private final CourseRepository courses;
    private final UserAccountRepository users;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final SectionRepository sections;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public CourseFacultyService(
            CourseFacultyRepository assignments,
            CourseRepository courses,
            UserAccountRepository users,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            SectionRepository sections,
            AuthorizationService authorization,
            AuditService audit) {
        this.assignments = assignments;
        this.courses = courses;
        this.users = users;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.sections = sections;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<CourseFacultyAssignment> list(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            Pageable pageable) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireAnyCourseRead(course.id(), course.departmentId());

        return assignments.findPage(
                institutionId, courseId, academicYearId, semesterId, sectionId, pageable);
    }

    @Transactional
    public CourseFacultyAssignment assign(
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.COURSE_UPDATE, course.id(), course.departmentId());

        if (facultyUserId == null) {
            throw new ValidationException("facultyUserId", "facultyUserId is required.");
        }
        if (academicYearId == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        if (semesterId == null) {
            throw new ValidationException("semesterId", "semesterId is required.");
        }

        UserAccount user = users.findById(facultyUserId)
                .filter(account -> institutionId.equals(account.institutionId()))
                .orElseThrow(() -> new NotFoundException("User", facultyUserId));
        if (user.status() != UserStatus.ACTIVE) {
            throw new ValidationException(
                    "facultyUserId", "Only active users can be assigned to a course.");
        }

        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("Academic year", academicYearId));
        Semester semester = semesters.findById(institutionId, semesterId)
                .orElseThrow(() -> new NotFoundException("Semester", semesterId));
        if (!semester.academicYearId().equals(academicYearId)) {
            throw new ValidationException(
                    "semesterId", "semesterId does not belong to the supplied academicYearId.");
        }

        if (sectionId != null) {
            Section section = sections.findById(institutionId, sectionId)
                    .orElseThrow(() -> new NotFoundException("Section", sectionId));
            if (!section.departmentId().equals(course.departmentId())) {
                throw new ValidationException(
                        "sectionId", "sectionId does not belong to the course's department.");
            }
            if (!section.academicYearId().equals(academicYearId)
                    || !section.semesterId().equals(semesterId)) {
                throw new ValidationException(
                        "sectionId",
                        "sectionId does not belong to the supplied academicYearId and semesterId.");
            }
        }

        if (assignments.existsAssignment(
                courseId, facultyUserId, academicYearId, semesterId, sectionId)) {
            throw new ConflictException(
                    "Faculty user is already assigned to this course offering.");
        }

        UUID id = UUID.randomUUID();
        try {
            assignments.insert(
                    id, courseId, facultyUserId, academicYearId, semesterId, sectionId, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException(
                    "Faculty user is already assigned to this course offering.");
        }

        CourseFacultyAssignment saved = assignments.findById(institutionId, id)
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted course faculty assignment could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public void unassign(
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            String reason) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        if (facultyUserId == null) {
            throw new ValidationException("userId", "userId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.COURSE_UPDATE, course.id(), course.departmentId());

        List<CourseFacultyAssignment> active = assignments.findActiveForUser(
                institutionId, courseId, facultyUserId, academicYearId, semesterId, sectionId);
        if (active.isEmpty()) {
            throw new NotFoundException("Course faculty assignment", facultyUserId);
        }

        String normalizedReason = reason == null || reason.isBlank() ? null : reason.strip();
        for (CourseFacultyAssignment assignment : active) {
            assignments.softDelete(assignment.id(), actorId);
            audit.recordSoftDelete(ENTITY, assignment.id(), snapshot(assignment), normalizedReason);
        }
    }

    private static Map<String, Object> snapshot(CourseFacultyAssignment assignment) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", assignment.id());
        values.put("courseId", assignment.courseId());
        values.put("facultyUserId", assignment.facultyUserId());
        values.put("academicYearId", assignment.academicYearId());
        values.put("semesterId", assignment.semesterId());
        values.put("sectionId", assignment.sectionId());
        return values;
    }
}
