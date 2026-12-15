package com.cie.attainment.calculation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CourseCoAttainmentRecord(
        UUID id,
        UUID calculationRunId,
        UUID policyVersionId,
        UUID courseId,
        UUID courseOutcomeId,
        UUID academicYearId,
        UUID semesterId,
        int coNumber,
        String coCode,
        BigDecimal targetLevel,
        BigDecimal formativePercent,
        BigDecimal formativeLevel,
        BigDecimal summativePercent,
        BigDecimal summativeLevel,
        BigDecimal directAttainment,
        BigDecimal indirectPercent,
        BigDecimal indirectLevel,
        BigDecimal finalAttainment,
        int studentsCounted,
        int studentsMeetingTarget,
        BigDecimal gapToTarget,
        Map<String, Object> calculationTrace,
        Instant createdAt,
        Instant updatedAt) {
}
