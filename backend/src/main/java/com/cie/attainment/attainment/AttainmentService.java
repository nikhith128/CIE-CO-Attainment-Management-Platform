package com.cie.attainment.attainment;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunRepository;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.CourseCoAttainmentRecord;
import com.cie.attainment.calculation.PoPsoResultRecord;
import com.cie.attainment.calculation.StudentCieResultRecord;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [PROVISIONAL] Read service for course PO/PSO attainment (direct and indirect separated),
 * per-student CIE scheme rollups, and department attainment summaries.
 */
@Service
public class AttainmentService {

    private final CourseRepository courses;
    private final DepartmentRepository departments;
    private final CalculationRunRepository runs;
    private final CalculationResultRepository results;
    private final CalculationPolicyRepository policies;
    private final StudentRepository students;
    private final AuthorizationService authorization;

    public AttainmentService(
            CourseRepository courses,
            DepartmentRepository departments,
            CalculationRunRepository runs,
            CalculationResultRepository results,
            CalculationPolicyRepository policies,
            StudentRepository students,
            AuthorizationService authorization) {
        this.courses = courses;
        this.departments = departments;
        this.runs = runs;
        this.results = results;
        this.policies = policies;
        this.students = students;
        this.authorization = authorization;
    }

    public record PoPsoItem(
            UUID id,
            String targetType,
            UUID targetId,
            String targetCode,
            String basis,
            BigDecimal weightedSum,
            BigDecimal maxWeight,
            BigDecimal percentage,
            BigDecimal grade,
            Map<String, Object> calculationTrace) {
    }

    public record CoursePoAttainmentView(
            UUID courseId,
            String courseCode,
            String courseTitle,
            UUID calculationRunId,
            UUID policyVersionId,
            String policyVersionName,
            CalculationRunStatus runStatus,
            boolean stale,
            Instant calculatedAt,
            boolean provisional,
            List<PoPsoItem> directPoResults,
            List<PoPsoItem> directPsoResults,
            List<PoPsoItem> indirectPoResults,
            List<PoPsoItem> indirectPsoResults) {
    }

    public record StudentCieItem(
            UUID studentId,
            String usn,
            String fullName,
            BigDecimal totalCieMarks,
            BigDecimal maxCieMarks,
            boolean meetsMinimums,
            Map<String, Object> componentBreakdown) {
    }

    public record CourseCieSummaryView(
            UUID courseId,
            String courseCode,
            String courseTitle,
            String courseType,
            UUID calculationRunId,
            UUID policyVersionId,
            boolean stale,
            Instant calculatedAt,
            boolean provisional,
            int totalStudents,
            int eligibleCount,
            int ineligibleCount,
            List<StudentCieItem> students) {
    }

    public record DepartmentCourseSummary(
            UUID courseId,
            String courseCode,
            String courseTitle,
            String courseType,
            UUID calculationRunId,
            CalculationRunStatus runStatus,
            boolean stale,
            Instant calculatedAt,
            int coCount,
            BigDecimal averageDirectAttainment,
            BigDecimal averageIndirectAttainment,
            int poDirectCount) {
    }

    public record DepartmentAttainmentView(
            UUID departmentId,
            String departmentCode,
            String departmentName,
            boolean provisional,
            int totalCourses,
            int calculatedCourses,
            BigDecimal departmentAverageDirect,
            BigDecimal departmentAverageIndirect,
            List<DepartmentCourseSummary> courses) {
    }

    @Transactional(readOnly = true)
    public CoursePoAttainmentView getCoursePoAttainment(UUID courseId, UUID runId) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ATTAINMENT_READ, course.id(), course.departmentId());

        CalculationRun run = resolveRun(course.id(), runId);
        String policyName = policies.findById(institutionId, run.policyVersionId())
                .map(CalculationPolicyVersion::versionName)
                .orElse(null);

        List<PoPsoResultRecord> rows = results.findPoPsoResultsByRun(course.id(), run.id());
        List<PoPsoItem> directPo = new ArrayList<>();
        List<PoPsoItem> directPso = new ArrayList<>();
        List<PoPsoItem> indirectPo = new ArrayList<>();
        List<PoPsoItem> indirectPso = new ArrayList<>();

        for (PoPsoResultRecord r : rows) {
            boolean isPo = r.programOutcomeId() != null;
            PoPsoItem item = new PoPsoItem(
                    r.id(),
                    isPo ? "PO" : "PSO",
                    isPo ? r.programOutcomeId() : r.programSpecificOutcomeId(),
                    r.targetCode(),
                    r.basis(),
                    r.weightedSum(),
                    r.maxWeight(),
                    r.percentage(),
                    r.grade(),
                    r.calculationTrace());
            if ("INDIRECT".equalsIgnoreCase(r.basis())) {
                if (isPo) {
                    indirectPo.add(item);
                } else {
                    indirectPso.add(item);
                }
            } else {
                if (isPo) {
                    directPo.add(item);
                } else {
                    directPso.add(item);
                }
            }
        }

        return new CoursePoAttainmentView(
                course.id(),
                course.code(),
                course.title(),
                run.id(),
                run.policyVersionId(),
                policyName,
                run.status(),
                run.status() == CalculationRunStatus.STALE,
                run.completedAt(),
                true,
                directPo,
                directPso,
                indirectPo,
                indirectPso);
    }

    @Transactional(readOnly = true)
    public CourseCieSummaryView getCourseCieSummary(UUID courseId, UUID runId) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ATTAINMENT_READ, course.id(), course.departmentId());

        CalculationRun run = resolveRun(course.id(), runId);
        List<StudentCieResultRecord> rows = results.findStudentCieResultsByRun(course.id(), run.id());

        List<StudentCieItem> items = new ArrayList<>(rows.size());
        int eligible = 0;
        for (StudentCieResultRecord r : rows) {
            Student s = students.findById(institutionId, r.studentId()).orElse(null);
            if (r.meetsMinimums()) {
                eligible++;
            }
            items.add(new StudentCieItem(
                    r.studentId(),
                    s == null ? null : s.usn(),
                    s == null ? null : s.fullName(),
                    r.totalCieMarks(),
                    r.maxCieMarks(),
                    r.meetsMinimums(),
                    r.componentBreakdown()));
        }

        return new CourseCieSummaryView(
                course.id(),
                course.code(),
                course.title(),
                course.courseType(),
                run.id(),
                run.policyVersionId(),
                run.status() == CalculationRunStatus.STALE,
                run.completedAt(),
                true,
                items.size(),
                eligible,
                items.size() - eligible,
                items);
    }

    @Transactional(readOnly = true)
    public DepartmentAttainmentView getDepartmentSummary(UUID departmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Department dept = departments.findById(institutionId, departmentId)
                .orElseThrow(() -> new NotFoundException("Department", departmentId));
        authorization.requireDepartment(Permission.ATTAINMENT_READ_DEPARTMENT, departmentId);

        List<Course> deptCourses = courses.findPage(institutionId, departmentId, PageRequest.of(0, 500))
                .getContent();
        List<DepartmentCourseSummary> summaries = new ArrayList<>(deptCourses.size());
        List<BigDecimal> deptDirects = new ArrayList<>();
        List<BigDecimal> deptIndirects = new ArrayList<>();
        int calculatedCount = 0;

        for (Course course : deptCourses) {
            CalculationRun run = runs.findCurrentOrLatestUsable(course.id()).orElse(null);
            if (run == null || !run.status().isReadableResult()) {
                summaries.add(new DepartmentCourseSummary(
                        course.id(), course.code(), course.title(), course.courseType(),
                        null, null, false, null, 0, null, null, 0));
                continue;
            }
            calculatedCount++;
            List<CourseCoAttainmentRecord> cos = results.findCoAttainmentsByRun(course.id(), run.id());
            List<PoPsoResultRecord> pos = results.findPoPsoResultsByRun(course.id(), run.id());

            BigDecimal avgDirect = averageNonNull(cos.stream().map(CourseCoAttainmentRecord::directAttainment).toList());
            BigDecimal avgIndirect = averageNonNull(cos.stream().map(CourseCoAttainmentRecord::indirectLevel).toList());
            if (avgDirect != null) {
                deptDirects.add(avgDirect);
            }
            if (avgIndirect != null) {
                deptIndirects.add(avgIndirect);
            }
            int poDirectCount = (int) pos.stream()
                    .filter(p -> !"INDIRECT".equalsIgnoreCase(p.basis()))
                    .count();

            summaries.add(new DepartmentCourseSummary(
                    course.id(),
                    course.code(),
                    course.title(),
                    course.courseType(),
                    run.id(),
                    run.status(),
                    run.status() == CalculationRunStatus.STALE,
                    run.completedAt(),
                    cos.size(),
                    avgDirect,
                    avgIndirect,
                    poDirectCount));
        }

        return new DepartmentAttainmentView(
                dept.id(),
                dept.code(),
                dept.name(),
                true,
                deptCourses.size(),
                calculatedCount,
                averageNonNull(deptDirects),
                averageNonNull(deptIndirects),
                summaries);
    }

    private CalculationRun resolveRun(UUID courseId, UUID runId) {
        CalculationRun run = (runId != null
                ? runs.findById(courseId, runId)
                : runs.findCurrentOrLatestUsable(courseId))
                .orElseThrow(() -> new NotFoundException("Calculation run", runId != null ? runId : courseId));
        if (!run.status().isReadableResult()) {
            throw new NotFoundException("Completed calculation run", run.id());
        }
        return run;
    }

    private static BigDecimal averageNonNull(List<BigDecimal> values) {
        List<BigDecimal> nonNull = values.stream().filter(java.util.Objects::nonNull).toList();
        if (nonNull.isEmpty()) {
            return null;
        }
        BigDecimal sum = nonNull.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(nonNull.size()), 2, RoundingMode.UP);
    }
}
