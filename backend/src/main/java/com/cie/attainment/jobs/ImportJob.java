package com.cie.attainment.jobs;

import java.time.Instant;
import java.util.UUID;

/** Read/domain model for {@code import_jobs}. */
public record ImportJob(
        UUID id,
        UUID institutionId,
        UUID courseId,
        UUID assessmentId,
        UUID uploadedBy,
        ImportJobType importType,
        String fileName,
        String fileType,
        Long fileSizeBytes,
        String fileHash,
        String storageKey,
        String sheetName,
        String idempotencyKey,
        ImportJobStatus status,
        int totalRows,
        int successfulRows,
        int warningRows,
        int failedRows,
        String errorSummaryJson,
        String sourceMetadataJson,
        Instant startedAt,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt) {
}
