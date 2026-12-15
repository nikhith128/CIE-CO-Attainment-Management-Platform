package com.cie.attainment.student;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course roster and enrollment management (FR-STU-004, FR-STU-005, FR-STU-006).
 */
@Service
public class CourseRosterService {

    static final String ENTITY = "enrollments";

    private final EnrollmentRepository enrollments;
    private final StudentRepository students;
    private final CourseRepository courses;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final SectionRepository sections;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public CourseRosterService(
            EnrollmentRepository enrollments,
            StudentRepository students,
            CourseRepository courses,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            SectionRepository sections,
            AuthorizationService authorization,
            AuditService audit) {
        this.enrollments = enrollments;
        this.students = students;
        this.courses = courses;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.sections = sections;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<CourseEnrollment> list(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            EnrollmentStatus status,
            Pageable pageable) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ROSTER_READ, course.id(), course.departmentId());

        return enrollments.findCourseRoster(
                institutionId, courseId, academicYearId, semesterId, sectionId, status, pageable);
    }

    @Transactional
    public CourseEnrollment enroll(
            UUID courseId,
            UUID studentId,
            String usn,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            LocalDate enrollmentDate) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        if (studentId == null && (usn == null || usn.isBlank())) {
            throw new ValidationException("studentId", "Either studentId or usn is required.");
        }
        if (academicYearId == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        if (semesterId == null) {
            throw new ValidationException("semesterId", "semesterId is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ROSTER_WRITE, course.id(), course.departmentId());

        Student student = resolveStudent(institutionId, studentId, usn);
        if (student.status() != StudentStatus.ACTIVE) {
            throw new ValidationException(
                    "studentId",
                    "Only ACTIVE students can be enrolled (current status: " + student.status() + ").");
        }

        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("AcademicYear", academicYearId));
        Semester semester = semesters.findById(institutionId, semesterId)
                .orElseThrow(() -> new NotFoundException("Semester", semesterId));
        if (!academicYearId.equals(semester.academicYearId())) {
            throw new ValidationException(
                    "semesterId", "Semester does not belong to the specified academic year.");
        }

        if (sectionId != null) {
            Section section = sections.findById(institutionId, sectionId)
                    .orElseThrow(() -> new NotFoundException("Section", sectionId));
            if (!course.departmentId().equals(section.departmentId())
                    || !academicYearId.equals(section.academicYearId())
                    || !semesterId.equals(section.semesterId())) {
                throw new ValidationException(
                        "sectionId",
                        "Section does not match the course department, academic year, and semester.");
            }
        }

        if (enrollments.existsEnrollment(student.id(), courseId, academicYearId, semesterId)) {
            throw new ConflictException(
                    ErrorCode.ROSTER_DUPLICATE_USN,
                    "Student '" + student.usn() + "' is already enrolled in this course offering.");
        }

        UUID enrollmentId = UUID.randomUUID();
        try {
            enrollments.insert(
                    enrollmentId,
                    student.id(),
                    courseId,
                    academicYearId,
                    semesterId,
                    sectionId,
                    enrollmentDate,
                    EnrollmentStatus.ACTIVE,
                    actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException(
                    ErrorCode.ROSTER_DUPLICATE_USN,
                    "Student '" + student.usn() + "' is already enrolled in this course offering.");
        }

        CourseEnrollment saved = enrollments.findById(institutionId, courseId, enrollmentId)
                .orElseThrow(() -> new IllegalStateException(
                        "Inserted enrollment could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved, course.departmentId()));
        return saved;
    }

    @Transactional
    public CourseEnrollment updateStatus(
            UUID courseId, UUID enrollmentId, EnrollmentStatus status, String reason) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        if (enrollmentId == null) {
            throw new ValidationException("enrollmentId", "enrollmentId is required.");
        }
        if (status == null) {
            throw new ValidationException("status", "status is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ROSTER_WRITE, course.id(), course.departmentId());

        CourseEnrollment existing = enrollments.findById(institutionId, courseId, enrollmentId)
                .orElseThrow(() -> new NotFoundException("Enrollment", enrollmentId));

        enrollments.updateStatus(enrollmentId, status, actorId);

        CourseEnrollment saved = enrollments.findById(institutionId, courseId, enrollmentId)
                .orElseThrow(() -> new IllegalStateException(
                        "Updated enrollment could not be read back"));
        String trimmedReason = reason == null || reason.isBlank() ? null : reason.strip();
        audit.recordUpdate(
                ENTITY,
                saved.id(),
                snapshot(existing, course.departmentId()),
                snapshot(saved, course.departmentId()),
                trimmedReason);
        return saved;
    }

    private Student resolveStudent(UUID institutionId, UUID studentId, String usn) {
        if (studentId != null) {
            return students.findById(institutionId, studentId)
                    .orElseThrow(() -> new NotFoundException("Student", studentId));
        }
        String normalizedUsn = UsnNormalizer.normalize(usn, "usn");
        return students.findByUsn(institutionId, normalizedUsn)
                .orElseThrow(() -> new ValidationException(
                        "usn",
                        "No student found with USN '" + normalizedUsn + "'."));
    }

    private static Map<String, Object> snapshot(CourseEnrollment enrollment, UUID departmentId) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", enrollment.id());
        map.put("departmentId", departmentId);
        map.put("courseId", enrollment.courseId());
        map.put("studentId", enrollment.studentId());
        map.put("usn", enrollment.usn());
        map.put("academicYearId", enrollment.academicYearId());
        map.put("semesterId", enrollment.semesterId());
        map.put("sectionId", enrollment.sectionId());
        map.put("status", enrollment.status().name());
        return map;
    }
}
