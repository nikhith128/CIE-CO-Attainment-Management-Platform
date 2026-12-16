package com.cie.attainment.reporting;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ExportJobRepository {

    Optional<ExportJob> findById(UUID institutionId, UUID jobId);

    Optional<ExportJob> findByIdempotencyKey(UUID institutionId, String idempotencyKey);

    void insert(ExportJob job, UUID actorId);

    void markRunning(UUID institutionId, UUID jobId, Instant startedAt, int progress, UUID actorId);

    void markSucceeded(
            UUID institutionId,
            UUID jobId,
            String fileName,
            String storageKey,
            String fileHash,
            Instant expiresAt,
            Instant completedAt,
            UUID actorId);

    void markFailed(
            UUID institutionId,
            UUID jobId,
            String errorCode,
            String errorMessage,
            Instant completedAt,
            UUID actorId);
}
