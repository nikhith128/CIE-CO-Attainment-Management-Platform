package com.cie.attainment.calculation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Persisted course PO/PSO attainment row from {@code po_pso_results}. */
public record PoPsoResultRecord(
        UUID id,
        UUID calculationRunId,
        UUID policyVersionId,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID programOutcomeId,
        UUID programSpecificOutcomeId,
        String targetCode,
        String basis,
        BigDecimal weightedSum,
        BigDecimal maxWeight,
        BigDecimal percentage,
        BigDecimal grade,
        Map<String, Object> calculationTrace,
        Instant calculatedAt,
        Instant createdAt,
        Instant updatedAt) {
}
