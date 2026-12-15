package com.cie.attainment.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Reusable versioned template row from {@code assessment_config}. */
public record AssessmentTemplate(
        UUID id,
        UUID institutionId,
        UUID courseId,
        String configName,
        String assessmentType,
        AssessmentCategory assessmentCategory,
        int versionNo,
        BigDecimal maxMarks,
        BigDecimal weightage,
        String structureJson,
        LocalDate effectiveFrom,
        Instant supersededAt,
        Instant createdAt,
        Instant updatedAt) {
}
