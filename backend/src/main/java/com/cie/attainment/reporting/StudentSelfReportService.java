package com.cie.attainment.reporting;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunRepository;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.StudentCieResultRecord;
import com.cie.attainment.calculation.StudentCoResultRecord;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [PROVISIONAL OQ-11] Individual student course report service.
 * Built cleanly with self/course RBAC checks, and switched OFF by default until
 * institutional approval enables {@code app.features.student-self-report-enabled=true}.
 */
@Service
public class StudentSelfReportService {

    private final boolean enabled;
    private final StudentRepository students;
    private final CourseRepository courses;
    private final CourseOutcomeRepository courseOutcomes;
    private final CalculationRunRepository runs;
    private final CalculationResultRepository results;
    private final AuthorizationService authorization;

    @Autowired
    public StudentSelfReportService(
            @Value("${app.features.student-self-report-enabled:false}") boolean enabled,
            StudentRepository students,
            CourseRepository courses,
            CourseOutcomeRepository courseOutcomes,
            CalculationRunRepository runs,
            CalculationResultRepository results,
            AuthorizationService authorization) {
        this.enabled = enabled;
        this.students = students;
        this.courses = courses;
        this.courseOutcomes = courseOutcomes;
        this.runs = runs;
        this.results = results;
        this.authorization = authorization;
    }

    public record StudentCoItem(
            UUID courseOutcomeId,
            String coCode,
            BigDecimal earnedMarks,
            BigDecimal maxMarks,
            BigDecimal percentage) {
    }

    public record StudentCourseReportView(
            UUID studentId,
            String usn,
            String fullName,
            UUID courseId,
            String courseCode,
            String courseTitle,
            UUID calculationRunId,
            Instant calculatedAt,
            boolean provisional,
            BigDecimal totalCieMarks,
            BigDecimal maxCieMarks,
            Boolean meetsMinimums,
            List<StudentCoItem> coResults) {
    }

    @Transactional(readOnly = true)
    public StudentCourseReportView getStudentCourseReport(UUID studentId, UUID courseId) {
        if (!enabled) {
            throw new ForbiddenException(
                    "Student self-report is disabled under provisional configuration (OQ-11).");
        }
        UUID institutionId = authorization.currentInstitutionId();
        Student student = students.findById(institutionId, studentId)
                .orElseThrow(() -> new NotFoundException("Student", studentId));
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));

        if (authorization.isAllowed(Permission.REPORT_READ_COURSE,
                com.cie.attainment.auth.permission.AccessContext.course(course.id(), course.departmentId()))) {
            // authorized at course level
        } else {
            UUID targetUserId = student.userId() != null ? student.userId() : UUID.randomUUID();
            authorization.requireSelf(Permission.REPORT_READ_SELF, targetUserId);
        }

        CalculationRun run = runs.findCurrentOrLatestUsable(course.id())
                .filter(r -> r.status().isReadableResult() && r.status() != CalculationRunStatus.STALE)
                .orElseThrow(() -> new NotFoundException("Completed calculation run", course.id()));

        Map<UUID, String> coCodes = courseOutcomes.findAllByCourse(institutionId, course.id()).stream()
                .collect(Collectors.toMap(CourseOutcome::id, CourseOutcome::coCode, (a, b) -> a));

        List<StudentCoItem> coItems = coCodes.keySet().stream()
                .flatMap(coId -> results.findStudentCoResults(course.id(), run.id(), coId).stream())
                .filter(r -> r.studentId().equals(student.id()))
                .map(r -> new StudentCoItem(
                        r.courseOutcomeId(),
                        coCodes.getOrDefault(r.courseOutcomeId(), ""),
                        r.earnedMarks(),
                        r.maxMarks(),
                        r.percentage()))
                .toList();

        StudentCieResultRecord cie = results.findStudentCieResultsByRun(course.id(), run.id()).stream()
                .filter(r -> r.studentId().equals(student.id()))
                .findFirst()
                .orElse(null);

        return new StudentCourseReportView(
                student.id(),
                student.usn(),
                student.fullName(),
                course.id(),
                course.code(),
                course.title(),
                run.id(),
                run.completedAt(),
                true,
                cie == null ? null : cie.totalCieMarks(),
                cie == null ? null : cie.maxCieMarks(),
                cie == null ? null : cie.meetsMinimums(),
                coItems);
    }
}
