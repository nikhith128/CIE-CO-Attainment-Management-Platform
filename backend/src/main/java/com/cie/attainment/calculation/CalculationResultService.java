package com.cie.attainment.calculation;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalculationResultService {

    private final CalculationRunRepository runs;
    private final CalculationResultRepository results;
    private final CourseRepository courses;
    private final AuthorizationService authorization;

    public CalculationResultService(
            CalculationRunRepository runs,
            CalculationResultRepository results,
            CourseRepository courses,
            AuthorizationService authorization) {
        this.runs = runs;
        this.results = results;
        this.courses = courses;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true)
    public List<CourseCoAttainmentRecord> listCoAttainment(UUID courseId, UUID runId) {
        Course course = requireReadableCourse(courseId);
        CalculationRun run = resolveRun(course.id(), runId);
        return results.findCoAttainmentsByRun(course.id(), run.id());
    }

    @Transactional(readOnly = true)
    public CourseCoAttainmentRecord getCoAttainment(UUID courseId, UUID coId, UUID runId) {
        Course course = requireReadableCourse(courseId);
        CalculationRun run = resolveRun(course.id(), runId);
        return results.findCoAttainment(course.id(), run.id(), coId)
                .orElseThrow(() -> new NotFoundException("CO attainment", coId));
    }

    @Transactional(readOnly = true)
    public List<StudentCoResultRecord> drilldown(UUID courseId, UUID coId, UUID runId) {
        Course course = requireReadableCourse(courseId);
        CalculationRun run = resolveRun(course.id(), runId);
        // ensure CO belongs to run
        results.findCoAttainment(course.id(), run.id(), coId)
                .orElseThrow(() -> new NotFoundException("CO attainment", coId));
        return results.findStudentCoResults(course.id(), run.id(), coId);
    }

    @Transactional(readOnly = true)
    public DashboardSnapshot dashboard(UUID courseId, UUID runId) {
        Course course = requireReadableCourse(courseId);
        CalculationRun run = resolveRun(course.id(), runId);
        List<CourseCoAttainmentRecord> rows = results.findCoAttainmentsByRun(course.id(), run.id());
        BigDecimal directAvg = average(rows.stream().map(CourseCoAttainmentRecord::directAttainment).toList());
        BigDecimal finalAvg = average(rows.stream().map(CourseCoAttainmentRecord::finalAttainment).toList());
        long below = rows.stream()
                .filter(r -> r.finalAttainment() != null && r.targetLevel() != null
                        && r.finalAttainment().compareTo(r.targetLevel()) < 0)
                .count();
        return new DashboardSnapshot(course.id(), run.id(), rows, directAvg, finalAvg, below);
    }

    private CalculationRun resolveRun(UUID courseId, UUID runId) {
        if (runId != null) {
            return runs.findById(courseId, runId)
                    .orElseThrow(() -> new NotFoundException("Calculation run", runId));
        }
        return runs.findCurrentSucceeded(courseId)
                .orElseThrow(() -> new ValidationException("runId",
                        "No current calculation run exists for this course. Trigger a calculation first."));
    }

    private Course requireReadableCourse(UUID courseId) {
        if (courseId == null) {
            throw new NotFoundException("Course", null);
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.CALCULATION_READ, course.id(), course.departmentId());
        return course;
    }

    private BigDecimal average(List<BigDecimal> values) {
        List<BigDecimal> present = values.stream().filter(v -> v != null).toList();
        if (present.isEmpty()) return null;
        BigDecimal sum = present.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(present.size()), 2, java.math.RoundingMode.HALF_UP);
    }

    public record DashboardSnapshot(
            UUID courseId,
            UUID calculationRunId,
            List<CourseCoAttainmentRecord> outcomes,
            BigDecimal averageDirectAttainment,
            BigDecimal averageFinalAttainment,
            long cosBelowTarget) {
    }
}

