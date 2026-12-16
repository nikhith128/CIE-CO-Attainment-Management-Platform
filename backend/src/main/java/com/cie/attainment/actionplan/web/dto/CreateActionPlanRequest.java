package com.cie.attainment.actionplan.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record CreateActionPlanRequest(
        @NotNull UUID academicYearId,
        UUID semesterId,
        UUID courseOutcomeId,
        UUID programOutcomeId,
        UUID previousPlanId,
        UUID calculationRunId,
        @NotBlank String title,
        BigDecimal targetValue,
        BigDecimal attainedValue,
        String observation,
        boolean aiGenerated,
        Map<String, Object> sourceMetrics,
        Map<String, Object> aiMetadata) {
}
