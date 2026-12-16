package com.cie.attainment.reporting.web.dto;

import com.cie.attainment.reporting.ReportType;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateSnapshotRequest(
        @NotNull ReportType reportType,
        UUID calculationRunId) {
}
