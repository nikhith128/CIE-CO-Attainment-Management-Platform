package com.cie.attainment.reporting;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunRepository;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.CourseCoAttainmentRecord;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Freezes and retrieves immutable {@link ReportSnapshot} records from persisted calculation outputs. */
@Service
public class ReportSnapshotService {

    private final ReportSnapshotRepository snapshots;
    private final CourseRepository courses;
    private final CalculationRunRepository runs;
    private final CalculationResultRepository results;
    private final CalculationPolicyRepository policies;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public ReportSnapshotService(
            ReportSnapshotRepository snapshots,
            CourseRepository courses,
            CalculationRunRepository runs,
            CalculationResultRepository results,
            CalculationPolicyRepository policies,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.snapshots = snapshots;
        this.courses = courses;
        this.runs = runs;
        this.results = results;
        this.policies = policies;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ReportSnapshot> listByCourse(UUID courseId, ReportType reportType, Pageable pageable) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireAny(
                Permission.REPORT_READ_COURSE,
                AccessContext.course(course.id(), course.departmentId()),
                Permission.REPORT_READ_DEPARTMENT,
                AccessContext.department(course.departmentId()));
        return snapshots.findPageByCourse(institutionId, course.id(), reportType, pageable);
    }

    @Transactional(readOnly = true)
    public ReportSnapshot get(UUID snapshotId) {
        if (snapshotId == null) {
            throw new ValidationException("snapshotId", "snapshotId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        ReportSnapshot snapshot = snapshots.findById(institutionId, snapshotId)
                .orElseThrow(() -> new NotFoundException("Report snapshot", snapshotId));
        authorization.requireAny(
                Permission.REPORT_READ_COURSE,
                AccessContext.course(snapshot.courseId(), snapshot.departmentId()),
                Permission.REPORT_READ_DEPARTMENT,
                AccessContext.department(snapshot.departmentId()));
        return snapshot;
    }

    @Transactional
    public ReportSnapshot freezeCourseSnapshot(UUID courseId, ReportType reportType, UUID runId) {
        if (reportType == null) {
            throw new ValidationException("reportType", "reportType is required.");
        }
        if (!reportType.isSupportedInCurrentPhase()) {
            throw new ConflictException("Report type '" + reportType + "' is not supported.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.REPORT_EXPORT_COURSE, course.id(), course.departmentId());

        CalculationRun run = runId != null
                ? runs.findById(course.id(), runId)
                        .orElseThrow(() -> new NotFoundException("Calculation run", runId))
                : runs.findCurrentSucceeded(course.id())
                        .orElseThrow(() -> new ConflictException(
                                "No current SUCCEEDED calculation run exists for this course."));

        if (run.status() != CalculationRunStatus.SUCCEEDED) {
            throw new ConflictException(
                    "Report snapshots require a SUCCEEDED calculation run (current status: " + run.status() + ").");
        }

        List<CourseCoAttainmentRecord> coRows = results.findCoAttainmentsByRun(course.id(), run.id());
        if (coRows.isEmpty()) {
            throw new ConflictException("Calculation run " + run.id() + " has no persisted CO attainment rows.");
        }

        UUID academicYearId = coRows.get(0).academicYearId();
        UUID semesterId = coRows.get(0).semesterId();
        CalculationPolicyVersion policy = policies.findById(institutionId, run.policyVersionId())
                .orElseThrow(() -> new NotFoundException("Calculation policy", run.policyVersionId()));

        int versionNo = snapshots.nextVersion(institutionId, reportType, course.id(), academicYearId, semesterId);
        Instant now = clock.instant();
        UUID actorId = authorization.currentUserId();
        UUID snapshotId = UUID.randomUUID();

        Map<String, Object> reportData = new LinkedHashMap<>();
        reportData.put("provisional", true);
        reportData.put("courseId", course.id().toString());
        reportData.put("courseCode", course.code());
        reportData.put("courseTitle", course.title());
        reportData.put("calculationRunId", run.id().toString());
        reportData.put("inputHash", run.inputHash());
        reportData.put("coAttainments", coRows.stream().map(ReportSnapshotService::coRowToMap).toList());

        var poRows = results.findPoPsoResultsByRun(course.id(), run.id());
        if (!poRows.isEmpty()) {
            reportData.put("poPsoResults", poRows.stream().map(p -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("targetType", p.programOutcomeId() != null ? "PO" : "PSO");
                m.put("targetCode", p.targetCode());
                m.put("basis", p.basis());
                m.put("weightedSum", p.weightedSum());
                m.put("maxWeight", p.maxWeight());
                m.put("percentage", p.percentage());
                m.put("grade", p.grade());
                return m;
            }).toList());
        }

        var cieRows = results.findStudentCieResultsByRun(course.id(), run.id());
        if (!cieRows.isEmpty()) {
            long eligibleCount = cieRows.stream().filter(c -> c.meetsMinimums()).count();
            reportData.put("cieSummary", Map.of(
                    "totalStudents", cieRows.size(),
                    "eligibleCount", eligibleCount,
                    "ineligibleCount", cieRows.size() - eligibleCount));
        }

        Map<String, Object> policyUsed = new LinkedHashMap<>();
        policyUsed.put("policyVersionId", policy.id().toString());
        policyUsed.put("versionNo", policy.versionNo());
        policyUsed.put("versionName", policy.versionName());
        policyUsed.put("formativeWeight", policy.formativeWeight());
        policyUsed.put("summativeWeight", policy.summativeWeight());
        policyUsed.put("directWeight", policy.directWeight());
        policyUsed.put("indirectWeight", policy.indirectWeight());
        policyUsed.put("targetStudentScorePct", policy.targetStudentScorePct());

        ReportSnapshot snapshot = new ReportSnapshot(
                snapshotId,
                institutionId,
                course.departmentId(),
                course.id(),
                academicYearId,
                semesterId,
                policy.id(),
                run.id(),
                reportType,
                versionNo,
                ReportSnapshotStatus.GENERATED,
                reportData,
                Map.of("calculationRunId", run.id().toString(), "inputHash", run.inputHash()),
                policyUsed,
                null,
                null,
                null,
                actorId,
                now,
                null,
                now,
                now);
        snapshots.insert(snapshot, actorId);
        audit.record(
                AuditAction.EXPORT,
                "report_snapshots",
                snapshotId,
                null,
                Map.of(
                        "courseId", course.id().toString(),
                        "reportType", reportType.name(),
                        "versionNo", versionNo,
                        "calculationRunId", run.id().toString()),
                "REPORT_SNAPSHOT_CREATED");
        return snapshot;
    }

    @Transactional
    public ReportSnapshot updateStatus(UUID snapshotId, ReportSnapshotStatus nextStatus) {
        if (nextStatus == null || nextStatus == ReportSnapshotStatus.GENERATED) {
            throw new ValidationException("status", "status must be REVIEWED, APPROVED, or ARCHIVED.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        ReportSnapshot existing = snapshots.findById(institutionId, snapshotId)
                .orElseThrow(() -> new NotFoundException("Report snapshot", snapshotId));
        authorization.requireDepartment(Permission.REVIEW_APPROVE, existing.departmentId());

        if (existing.status() == ReportSnapshotStatus.ARCHIVED) {
            throw new ConflictException("Archived snapshots cannot change status.");
        }

        UUID actorId = authorization.currentUserId();
        Instant now = clock.instant();
        Instant archivedAt = nextStatus == ReportSnapshotStatus.ARCHIVED ? now : existing.archivedAt();
        snapshots.updateStatus(institutionId, existing.id(), nextStatus, archivedAt, actorId);

        audit.record(
                nextStatus == ReportSnapshotStatus.APPROVED ? AuditAction.APPROVE : AuditAction.UPDATE,
                "report_snapshots",
                existing.id(),
                Map.of("status", existing.status().name()),
                Map.of("status", nextStatus.name()),
                null);

        return new ReportSnapshot(
                existing.id(), existing.institutionId(), existing.departmentId(), existing.courseId(),
                existing.academicYearId(), existing.semesterId(), existing.policyVersionId(),
                existing.calculationRunId(), existing.reportType(), existing.versionNo(),
                nextStatus, existing.reportData(), existing.mappingsUsed(), existing.policyUsed(),
                existing.fileName(), existing.storageKey(), existing.fileHash(),
                existing.generatedBy(), existing.generatedAt(), archivedAt,
                existing.createdAt(), now);
    }

    private static Map<String, Object> coRowToMap(CourseCoAttainmentRecord r) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("courseOutcomeId", r.courseOutcomeId().toString());
        row.put("coNumber", r.coNumber());
        row.put("coCode", r.coCode());
        row.put("studentsCounted", r.studentsCounted());
        row.put("studentsMeetingTarget", r.studentsMeetingTarget());
        row.put("formativePercent", r.formativePercent());
        row.put("formativeLevel", r.formativeLevel());
        row.put("summativePercent", r.summativePercent());
        row.put("summativeLevel", r.summativeLevel());
        row.put("directAttainment", r.directAttainment());
        row.put("indirectPercent", r.indirectPercent());
        row.put("indirectLevel", r.indirectLevel());
        row.put("finalAttainment", r.finalAttainment());
        row.put("targetLevel", r.targetLevel());
        row.put("gapToTarget", r.gapToTarget());
        return row;
    }
}
