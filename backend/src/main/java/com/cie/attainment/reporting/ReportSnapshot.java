package com.cie.attainment.reporting;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Immutable report snapshot persisted in {@code report_snapshots} ({@code V8}). */
public record ReportSnapshot(
        UUID id,
        UUID institutionId,
        UUID departmentId,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID policyVersionId,
        UUID calculationRunId,
        ReportType reportType,
        int versionNo,
        ReportSnapshotStatus status,
        Map<String, Object> reportData,
        Map<String, Object> mappingsUsed,
        Map<String, Object> policyUsed,
        String fileName,
        String storageKey,
        String fileHash,
        UUID generatedBy,
        Instant generatedAt,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt) {
}
