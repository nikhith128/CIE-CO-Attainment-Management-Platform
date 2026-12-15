package com.cie.attainment.calculation.web.dto;

import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.CalculationRunType;
import com.cie.attainment.calculation.CalculationTriggerReason;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CalculationRunResponse(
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

    public static CalculationRunResponse from(CalculationRun run) {
        return new CalculationRunResponse(
                run.id(),
                run.courseId(),
                run.policyVersionId(),
                run.runType(),
                run.status(),
                run.isCurrent(),
                run.inputHash(),
                run.supersedesRunId(),
                run.triggeredBy(),
                run.triggerReason(),
                run.studentCount(),
                run.errorCode(),
                run.errorMessage(),
                run.startedAt(),
                run.completedAt(),
                run.traceJson(),
                run.createdAt(),
                run.updatedAt());
    }
}
