package com.cie.attainment.jobs;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Job inspection and cancellation service (`GET /api/jobs`, `GET /api/jobs/{jobId}`,
 * `POST /api/jobs/{jobId}/cancel`).
 */
@Service
public class JobService {

    private final ImportJobRepository jobs;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public JobService(
            ImportJobRepository jobs,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.jobs = jobs;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ImportJob> list(
            ImportJobType importType, ImportJobStatus status, UUID courseId, Pageable pageable) {
        authorization.requireInstitution(Permission.JOB_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        return jobs.findPage(institutionId, importType, status, courseId, pageable);
    }

    @Transactional(readOnly = true)
    public ImportJob get(UUID jobId) {
        if (jobId == null) {
            throw new ValidationException("jobId", "jobId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID callerId = authorization.currentUserId();

        ImportJob job = jobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("Job", jobId));
        if (!callerId.equals(job.uploadedBy())) {
            authorization.requireInstitution(Permission.JOB_MANAGE);
        }
        return job;
    }

    @Transactional
    public ImportJob cancel(UUID jobId) {
        if (jobId == null) {
            throw new ValidationException("jobId", "jobId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID callerId = authorization.currentUserId();

        ImportJob job = jobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("Job", jobId));
        if (!callerId.equals(job.uploadedBy())) {
            authorization.requireInstitution(Permission.JOB_MANAGE);
        }
        if (!job.status().isCancellable()) {
            throw new ConflictException(
                    "Job in status '" + job.status() + "' can no longer be cancelled.");
        }

        Instant now = clock.instant();
        Instant startedAt = job.startedAt() == null ? now : job.startedAt();
        jobs.updateStatus(
                institutionId,
                jobId,
                ImportJobStatus.CANCELLED,
                job.successfulRows(),
                job.warningRows(),
                job.failedRows(),
                job.errorSummaryJson(),
                startedAt,
                now,
                callerId);

        audit.recordAction(AuditAction.OTHER, "import_jobs", jobId, "JOB_CANCELLED");
        return jobs.findById(institutionId, jobId)
                .orElseThrow(() -> new IllegalStateException("Cancelled job could not be read back"));
    }
}
