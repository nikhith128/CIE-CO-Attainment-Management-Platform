package com.cie.attainment.reporting.web.dto;

import com.cie.attainment.reporting.ExportFormat;
import com.cie.attainment.reporting.ExportJob;
import com.cie.attainment.reporting.ExportJobStatus;
import com.cie.attainment.reporting.ReportType;
import java.time.Instant;
import java.util.UUID;

public record ExportJobResponse(
        UUID jobId,
        UUID courseId,
        UUID reportSnapshotId,
        ReportType reportType,
        String scopeType,
        ExportFormat format,
        ExportJobStatus status,
        int progress,
        String fileName,
        String fileHash,
        Instant expiresAt,
        String errorCode,
        String errorMessage,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt) {

    public static ExportJobResponse from(ExportJob j) {
        return new ExportJobResponse(
                j.id(), j.courseId(), j.reportSnapshotId(), j.reportType(), j.scopeType(),
                j.format(), j.status(), j.progress(), j.fileName(), j.fileHash(),
                j.expiresAt(), j.errorCode(), j.errorMessage(),
                j.createdAt(), j.startedAt(), j.completedAt());
    }
}
