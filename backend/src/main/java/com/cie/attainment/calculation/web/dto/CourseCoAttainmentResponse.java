package com.cie.attainment.calculation.web.dto;

import com.cie.attainment.calculation.CourseCoAttainmentRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CourseCoAttainmentResponse(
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

    public static CourseCoAttainmentResponse from(CourseCoAttainmentRecord r) {
        return new CourseCoAttainmentResponse(
                r.id(), r.calculationRunId(), r.policyVersionId(), r.courseId(), r.courseOutcomeId(),
                r.academicYearId(), r.semesterId(), r.coNumber(), r.coCode(), r.targetLevel(),
                r.formativePercent(), r.formativeLevel(), r.summativePercent(), r.summativeLevel(),
                r.directAttainment(), r.indirectPercent(), r.indirectLevel(), r.finalAttainment(),
                r.studentsCounted(), r.studentsMeetingTarget(), r.gapToTarget(), r.calculationTrace(),
                r.createdAt(), r.updatedAt());
    }
}
