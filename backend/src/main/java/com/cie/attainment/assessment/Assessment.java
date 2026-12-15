package com.cie.attainment.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Assessment offering row from {@code assessments}, enriched with {@code departmentId}. */
public record Assessment(
        UUID id,
        UUID courseId,
        UUID departmentId,
        UUID academicYearId,
        UUID semesterId,
        UUID sectionId,
        UUID configId,
        UUID parentAssessmentId,
        String assessmentType,
        AssessmentCategory assessmentCategory,
        String assessmentName,
        String componentLabel,
        LocalDate assessmentDate,
        AssessmentStatus status,
        BigDecimal maxMarks,
        BigDecimal weightage,
        String choiceRuleJson,
        Instant lockedAt,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt) {
}
