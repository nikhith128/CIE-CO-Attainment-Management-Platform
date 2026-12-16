package com.cie.attainment.reporting;

import java.time.Instant;
import java.util.UUID;

/** Asynchronous report export job persisted in {@code export_jobs} ({@code V17}). */
public record ExportJob(
        UUID id,
        UUID institutionId,
        UUID courseId,
        UUID reportSnapshotId,
        UUID requestedBy,
        ReportType reportType,
        String scopeType,
        ExportFormat format,
        ExportJobStatus status,
        int progress,
        String idempotencyKey,
        String fileName,
        String storageKey,
        String fileHash,
        Instant expiresAt,
        String errorCode,
        String errorMessage,
        Instant startedAt,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt) {
}
