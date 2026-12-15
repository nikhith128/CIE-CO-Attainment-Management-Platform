package com.cie.attainment.marks;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages conducted/attended class counts for a course offering ({@code FR-ATT-001..005}). */
@Service
public class AttendanceService {

    public record AttendanceItemCommand(
            UUID studentId, int classesConducted, int classesAttended, EntrySource entrySource) {
    }

    public record SaveAttendanceCommand(
            UUID academicYearId,
            UUID semesterId,
            UUID assessmentId,
            Long version,
            List<AttendanceItemCommand> records) {
    }

    public record AttendanceView(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID assessmentId,
            long version,
            List<AttendanceRecord> records,
            boolean calculationStale) {
    }

    private final AttendanceRepository attendance;
    private final CourseRepository courses;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final AssessmentRepository assessments;
    private final EnrollmentRepository enrollments;
    private final CalculationStalenessRepository staleness;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public AttendanceService(
            AttendanceRepository attendance,
            CourseRepository courses,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            AssessmentRepository assessments,
            EnrollmentRepository enrollments,
            CalculationStalenessRepository staleness,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.attendance = attendance;
        this.courses = courses;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.assessments = assessments;
        this.enrollments = enrollments;
        this.staleness = staleness;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AttendanceView getAttendance(
            UUID courseId, UUID academicYearId, UUID semesterId, UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ATTENDANCE_READ, course.id(), course.departmentId());
        validateOffering(institutionId, courseId, academicYearId, semesterId, assessmentId, false);

        List<AttendanceRecord> stored = attendance.findByCourseOffering(
                institutionId, courseId, academicYearId, semesterId, assessmentId);
        Map<UUID, AttendanceRecord> byStudent = stored.stream()
                .collect(Collectors.toMap(AttendanceRecord::studentId, Function.identity()));

        List<CourseEnrollment> roster = enrollments
                .findCourseRoster(
                        institutionId,
                        courseId,
                        academicYearId,
                        semesterId,
                        null,
                        EnrollmentStatus.ACTIVE,
                        PageRequest.of(0, 1000))
                .getContent();

        Instant now = Instant.now(clock);
        List<AttendanceRecord> rows = new ArrayList<>();
        for (CourseEnrollment enrolled : roster) {
            AttendanceRecord existing = byStudent.get(enrolled.studentId());
            if (existing != null) {
                rows.add(existing);
            } else {
                rows.add(new AttendanceRecord(
                        null,
                        enrolled.studentId(),
                        enrolled.usn(),
                        enrolled.fullName(),
                        courseId,
                        academicYearId,
                        semesterId,
                        assessmentId,
                        0,
                        0,
                        null,
                        EntrySource.MANUAL,
                        null,
                        now,
                        now));
            }
        }

        long rev = attendance.currentRevision(courseId, academicYearId, semesterId, assessmentId);
        return new AttendanceView(courseId, academicYearId, semesterId, assessmentId, rev, rows, false);
    }

    @Transactional
    public AttendanceView saveAttendance(
            UUID courseId, SaveAttendanceCommand command, String ifMatchHeader) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(
                Permission.ATTENDANCE_WRITE, course.id(), course.departmentId());

        validateOffering(
                institutionId,
                courseId,
                command.academicYearId(),
                command.semesterId(),
                command.assessmentId(),
                true);

        long currentRev = attendance.currentRevision(
                courseId, command.academicYearId(), command.semesterId(), command.assessmentId());
        Long expectedVersion = resolveExpectedVersion(command.version(), ifMatchHeader);
        if (expectedVersion != null && !expectedVersion.equals(currentRev)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Attendance was modified concurrently (expected version "
                            + expectedVersion + ", actual " + currentRev + ").");
        }

        Map<UUID, CourseEnrollment> rosterByStudent = enrollments
                .findCourseRoster(
                        institutionId,
                        courseId,
                        command.academicYearId(),
                        command.semesterId(),
                        null,
                        EnrollmentStatus.ACTIVE,
                        PageRequest.of(0, 2000))
                .getContent()
                .stream()
                .collect(Collectors.toMap(CourseEnrollment::studentId, Function.identity()));

        Set<UUID> seenStudents = new HashSet<>();
        Instant now = Instant.now(clock);
        List<AttendanceRecord> saved = new ArrayList<>();

        for (AttendanceItemCommand item : command.records()) {
            if (!seenStudents.add(item.studentId())) {
                throw new ValidationException(
                        "records", "Duplicate studentId " + item.studentId() + " in request.");
            }
            CourseEnrollment enrollment = rosterByStudent.get(item.studentId());
            if (enrollment == null) {
                throw new ApiException(
                        ErrorCode.ROSTER_UNKNOWN_STUDENT,
                        "Student " + item.studentId() + " is not enrolled in this course offering.");
            }
            if (item.classesConducted() < 0
                    || item.classesAttended() < 0
                    || item.classesAttended() > item.classesConducted()) {
                throw new ApiException(
                        ErrorCode.ATTENDANCE_INVALID_COUNT,
                        "classesAttended must be between 0 and classesConducted.");
            }

            BigDecimal derivedPercent = item.classesConducted() > 0
                    ? BigDecimal.valueOf(item.classesAttended() * 100L)
                            .divide(BigDecimal.valueOf(item.classesConducted()), 2, RoundingMode.HALF_UP)
                    : null;

            AttendanceRecord record = new AttendanceRecord(
                    UUID.randomUUID(),
                    item.studentId(),
                    enrollment.usn(),
                    enrollment.fullName(),
                    courseId,
                    command.academicYearId(),
                    command.semesterId(),
                    command.assessmentId(),
                    item.classesAttended(),
                    item.classesConducted(),
                    derivedPercent,
                    item.entrySource() == null ? EntrySource.MANUAL : item.entrySource(),
                    null,
                    now,
                    now);
            attendance.upsert(record, actorId);
            saved.add(record);
        }

        boolean stale = !saved.isEmpty() && staleness.markCourseRunsStale(courseId, actorId) > 0;
        long newRev = attendance.currentRevision(
                courseId, command.academicYearId(), command.semesterId(), command.assessmentId());

        audit.record(
                AuditAction.UPDATE,
                "attendance",
                courseId,
                null,
                Map.<String, Object>of(
                        "academicYearId", command.academicYearId(),
                        "semesterId", command.semesterId(),
                        "savedCount", saved.size(),
                        "calculationStale", stale),
                "ATTENDANCE_SAVED");

        return new AttendanceView(
                courseId,
                command.academicYearId(),
                command.semesterId(),
                command.assessmentId(),
                newRev,
                saved,
                stale);
    }

    private void validateOffering(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID assessmentId,
            boolean checkMutable) {
        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("AcademicYear", academicYearId));
        Semester semester = semesters.findById(institutionId, semesterId)
                .orElseThrow(() -> new NotFoundException("Semester", semesterId));
        if (!semester.academicYearId().equals(academicYearId)) {
            throw new ValidationException(
                    "semesterId", "Semester does not belong to the specified academicYearId.");
        }
        if (assessmentId != null) {
            Assessment assessment = assessments.findById(institutionId, assessmentId)
                    .orElseThrow(() -> new NotFoundException("Assessment", assessmentId));
            if (!assessment.courseId().equals(courseId)) {
                throw new ValidationException(
                        "assessmentId", "Assessment does not belong to this course.");
            }
            if (checkMutable && assessment.status() == AssessmentStatus.LOCKED) {
                throw new ConflictException(
                        ErrorCode.ASSESSMENT_LOCKED,
                        "Assessment is locked; attendance for it cannot be updated.");
            }
        }
    }

    private Long resolveExpectedVersion(Long bodyVersion, String ifMatchHeader) {
        if (bodyVersion != null) {
            return bodyVersion;
        }
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            return null;
        }
        String stripped = ifMatchHeader.strip().replace("\"", "");
        if ("*".equals(stripped)) {
            return null;
        }
        try {
            return Long.parseLong(stripped);
        } catch (NumberFormatException ex) {
            throw new ValidationException("If-Match", "Invalid If-Match revision header.");
        }
    }
}
