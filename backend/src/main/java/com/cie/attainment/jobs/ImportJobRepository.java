package com.cie.attainment.jobs;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code import_jobs}. */
public interface ImportJobRepository {

    Page<ImportJob> findPage(
            UUID institutionId,
            ImportJobType importType,
            ImportJobStatus status,
            UUID courseId,
            Pageable pageable);

    Optional<ImportJob> findById(UUID institutionId, UUID jobId);

    Optional<ImportJob> findByIdempotencyKey(UUID institutionId, String idempotencyKey);

    void insert(ImportJob job, UUID actorId);

    void updateStatus(
            UUID institutionId,
            UUID jobId,
            ImportJobStatus status,
            int successfulRows,
            int warningRows,
            int failedRows,
            String errorSummaryJson,
            Instant startedAt,
            Instant completedAt,
            UUID actorId);
}
