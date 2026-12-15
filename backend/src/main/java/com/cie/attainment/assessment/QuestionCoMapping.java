package com.cie.attainment.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Versioned Question-to-CO mapping row from {@code question_co_mapping}. */
public record QuestionCoMapping(
        UUID id,
        UUID questionId,
        String questionLabel,
        UUID courseOutcomeId,
        String coCode,
        BigDecimal mappingWeight,
        int versionNo,
        UUID supersedesId,
        Instant effectiveFrom,
        Instant supersededAt,
        String changeReason,
        Instant createdAt,
        Instant updatedAt) {
}
