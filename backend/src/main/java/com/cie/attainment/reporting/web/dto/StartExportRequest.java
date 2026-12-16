package com.cie.attainment.reporting.web.dto;

import com.cie.attainment.reporting.ExportFormat;
import com.cie.attainment.reporting.ReportType;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StartExportRequest(
        @NotNull UUID courseId,
        ReportType reportType,
        @NotNull ExportFormat format,
        UUID reportSnapshotId,
        UUID calculationRunId) {
}
