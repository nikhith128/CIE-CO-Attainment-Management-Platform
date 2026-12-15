package com.cie.attainment.calculation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record StudentCoResultRecord(
        UUID id,
        UUID calculationRunId,
        UUID policyVersionId,
        UUID studentId,
        UUID courseId,
        UUID courseOutcomeId,
        UUID academicYearId,
        UUID semesterId,
        BigDecimal earnedMarks,
        BigDecimal maxMarks,
        BigDecimal percentageExact,
        BigDecimal percentage,
        int mappedQuestionCount,
        Map<String, Object> explanation,
        Instant createdAt,
        Instant updatedAt) {
}
