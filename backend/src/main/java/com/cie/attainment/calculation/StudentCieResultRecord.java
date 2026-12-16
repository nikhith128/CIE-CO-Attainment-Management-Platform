package com.cie.attainment.calculation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Persisted per-student CIE scheme summary row from {@code student_cie_results}. */
public record StudentCieResultRecord(
        UUID id,
        UUID calculationRunId,
        UUID policyVersionId,
        UUID schemeId,
        UUID studentId,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        String courseType,
        BigDecimal totalCieMarks,
        BigDecimal maxCieMarks,
        boolean meetsMinimums,
        Map<String, Object> componentBreakdown,
        Instant calculatedAt,
        Instant createdAt,
        Instant updatedAt) {
}
