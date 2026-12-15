package com.cie.attainment.calculation.web.dto;

import com.cie.attainment.calculation.StudentCoResultRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record StudentCoResultResponse(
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

    public static StudentCoResultResponse from(StudentCoResultRecord r) {
        return new StudentCoResultResponse(
                r.id(), r.calculationRunId(), r.policyVersionId(), r.studentId(), r.courseId(), r.courseOutcomeId(),
                r.academicYearId(), r.semesterId(), r.earnedMarks(), r.maxMarks(), r.percentageExact(), r.percentage(),
                r.mappedQuestionCount(), r.explanation(), r.createdAt(), r.updatedAt());
    }
}
