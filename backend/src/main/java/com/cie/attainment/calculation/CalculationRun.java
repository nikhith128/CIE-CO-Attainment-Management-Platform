package com.cie.attainment.calculation;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable calculation run header row from {@code calculation_runs}.
 */
public record CalculationRun(
        UUID id,
        UUID courseId,
        UUID policyVersionId,
        CalculationRunType runType,
        CalculationRunStatus status,
        boolean isCurrent,
        String inputHash,
        UUID supersedesRunId,
        UUID triggeredBy,
        CalculationTriggerReason triggerReason,
        Integer studentCount,
        String errorCode,
        String errorMessage,
        Instant startedAt,
        Instant completedAt,
        Map<String, Object> traceJson,
        Instant createdAt,
        Instant updatedAt) {
}
