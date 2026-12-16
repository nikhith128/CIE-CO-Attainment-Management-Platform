package com.cie.attainment.reporting;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.excel.SpreadsheetSanitizer;
import com.cie.attainment.storage.ObjectStorage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates and serves immutable file export jobs backed by {@link ReportSnapshot} and {@link ObjectStorage}. */
@Service
public class ExportJobService {

    private static final Duration DOWNLOAD_TTL = Duration.ofHours(24);

    private final ExportJobRepository jobs;
    private final ReportSnapshotService snapshotService;
    private final ReportExporter exporter;
    private final ObjectStorage storage;
    private final CourseRepository courses;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;
    private final boolean requireApprovalForExport;

    public ExportJobService(
            ExportJobRepository jobs,
            ReportSnapshotService snapshotService,
            ReportExporter exporter,
            ObjectStorage storage,
            CourseRepository courses,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this(jobs, snapshotService, exporter, storage, courses, authorization, audit, clock, true);
    }

    @Autowired
    public ExportJobService(
            ExportJobRepository jobs,
            ReportSnapshotService snapshotService,
            ReportExporter exporter,
            ObjectStorage storage,
            CourseRepository courses,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock,
            @Value("${app.features.require-report-approval-for-export:true}") boolean requireApprovalForExport) {
        this.jobs = jobs;
        this.snapshotService = snapshotService;
        this.exporter = exporter;
        this.storage = storage;
        this.courses = courses;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
        this.requireApprovalForExport = requireApprovalForExport;
    }

    public record DownloadedExport(String fileName, ExportFormat format, byte[] content) {
    }

    @Transactional
    public ExportJob startExport(
            UUID courseId,
            ReportType reportType,
            ExportFormat format,
            UUID snapshotId,
            UUID calculationRunId,
            String idempotencyKey) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        if (format == null) {
            throw new ValidationException("format", "format is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.REPORT_EXPORT_COURSE, course.id(), course.departmentId());

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = jobs.findByIdempotencyKey(institutionId, idempotencyKey.strip());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        ReportSnapshot snapshot;
        if (requireApprovalForExport) {
            if (snapshotId == null) {
                throw new ConflictException(
                        "Report export requires an APPROVED reportSnapshotId (HOD approval gate [PROVISIONAL OQ-14]).");
            }
            snapshot = snapshotService.get(snapshotId);
            if (snapshot.status() != ReportSnapshotStatus.APPROVED) {
                throw new ConflictException(
                        "Report snapshot must be APPROVED by HOD before export (current status: "
                                + snapshot.status() + ") [PROVISIONAL OQ-14].");
            }
        } else {
            snapshot = snapshotId != null
                    ? snapshotService.get(snapshotId)
                    : snapshotService.freezeCourseSnapshot(course.id(), reportType, calculationRunId);
        }

        if (!course.id().equals(snapshot.courseId())) {
            throw new ValidationException("reportSnapshotId", "Snapshot does not belong to the specified course.");
        }

        UUID actorId = authorization.currentUserId();
        UUID jobId = UUID.randomUUID();
        Instant now = clock.instant();
        ExportJob queued = new ExportJob(
                jobId, institutionId, course.id(), snapshot.id(), actorId,
                snapshot.reportType(), "COURSE", format, ExportJobStatus.QUEUED, 0,
                idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.strip(),
                null, null, null, null, null, null, null, null, now, now);
        jobs.insert(queued, actorId);
        jobs.markRunning(institutionId, jobId, now, 25, actorId);

        try {
            byte[] bytes = exporter.render(snapshot, format);
            String base = SpreadsheetSanitizer.sanitizeFilename(
                    course.code() + "-" + snapshot.reportType().name().toLowerCase() + "-v" + snapshot.versionNo(),
                    "report");
            String fileName = base + format.extension();
            String storageKey = "exports/" + institutionId + "/" + jobId + "/" + fileName;
            ObjectStorage.StoredObject stored = storage.store(storageKey, bytes);

            Instant completedAt = clock.instant();
            Instant expiresAt = completedAt.plus(DOWNLOAD_TTL);
            jobs.markSucceeded(
                    institutionId, jobId, fileName, stored.storageKey(), stored.sha256Hex(),
                    expiresAt, completedAt, actorId);
            audit.record(
                    AuditAction.EXPORT,
                    "export_jobs",
                    jobId,
                    null,
                    Map.of(
                            "courseId", course.id().toString(),
                            "snapshotId", snapshot.id().toString(),
                            "format", format.name(),
                            "fileHash", stored.sha256Hex()),
                    "REPORT_EXPORT_SUCCEEDED");
            return new ExportJob(
                    jobId, institutionId, course.id(), snapshot.id(), actorId,
                    snapshot.reportType(), "COURSE", format, ExportJobStatus.SUCCEEDED, 100,
                    queued.idempotencyKey(), fileName, stored.storageKey(), stored.sha256Hex(),
                    expiresAt, null, null, now, completedAt, now, completedAt);
        } catch (RuntimeException ex) {
            jobs.markFailed(institutionId, jobId, ErrorCode.EXPORT_JOB_FAILED.name(), ex.getMessage(), clock.instant(), actorId);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public ExportJob getJob(UUID jobId) {
        if (jobId == null) {
            throw new ValidationException("jobId", "jobId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        ExportJob job = jobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("Export job", jobId));
        authorizeJobAccess(institutionId, job);
        return job;
    }

    @Transactional(readOnly = true)
    public DownloadedExport download(UUID jobId) {
        ExportJob job = getJob(jobId);
        if (job.status() != ExportJobStatus.SUCCEEDED || job.storageKey() == null) {
            throw new ConflictException("Export job " + jobId + " has no downloadable file yet.");
        }
        if (job.expiresAt() != null && clock.instant().isAfter(job.expiresAt())) {
            throw new com.cie.attainment.common.error.ApiException(
                    ErrorCode.EXPORT_LINK_EXPIRED, "Export download link has expired.") {
            };
        }
        byte[] content = storage.load(job.storageKey());
        return new DownloadedExport(job.fileName(), job.format(), content);
    }

    private void authorizeJobAccess(UUID institutionId, ExportJob job) {
        UUID callerId = authorization.currentUserId();
        if (callerId.equals(job.requestedBy())) {
            return;
        }
        if (job.courseId() != null) {
            Course course = courses.findById(institutionId, job.courseId())
                    .orElseThrow(() -> new NotFoundException("Export job", job.id()));
            authorization.requireAny(
                    Permission.REPORT_READ_COURSE,
                    AccessContext.course(course.id(), course.departmentId()),
                    Permission.REPORT_READ_DEPARTMENT,
                    AccessContext.department(course.departmentId()));
        } else {
            authorization.requireInstitution(Permission.JOB_MANAGE);
        }
    }
}
