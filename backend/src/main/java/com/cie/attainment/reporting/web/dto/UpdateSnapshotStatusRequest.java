package com.cie.attainment.reporting.web.dto;

import com.cie.attainment.reporting.ReportSnapshotStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateSnapshotStatusRequest(@NotNull ReportSnapshotStatus status) {
}
