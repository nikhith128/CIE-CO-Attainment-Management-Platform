package com.cie.attainment.reporting.web.dto;

import com.cie.attainment.reporting.ReportSnapshot;
import com.cie.attainment.reporting.ReportSnapshotStatus;
import com.cie.attainment.reporting.ReportType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ReportSnapshotResponse(
        UUID id,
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
        UUID generatedBy,
        Instant generatedAt,
        Instant archivedAt) {

    public static ReportSnapshotResponse from(ReportSnapshot s) {
        return new ReportSnapshotResponse(
                s.id(), s.courseId(), s.academicYearId(), s.semesterId(), s.policyVersionId(),
                s.calculationRunId(), s.reportType(), s.versionNo(), s.status(),
                s.reportData(), s.mappingsUsed(), s.policyUsed(),
                s.generatedBy(), s.generatedAt(), s.archivedAt());
    }
}
