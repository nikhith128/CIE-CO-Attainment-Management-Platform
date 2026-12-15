package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.QuestionCoMapping;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Response view of an active versioned question-to-CO mapping. */
public record QuestionCoMappingResponse(
        UUID id,
        UUID questionId,
        String questionLabel,
        UUID courseOutcomeId,
        String coCode,
        BigDecimal mappingWeight,
        int versionNo,
        UUID supersedesId,
        Instant effectiveFrom,
        String changeReason) {

    public static QuestionCoMappingResponse from(QuestionCoMapping mapping) {
        return new QuestionCoMappingResponse(
                mapping.id(),
                mapping.questionId(),
                mapping.questionLabel(),
                mapping.courseOutcomeId(),
                mapping.coCode(),
                mapping.mappingWeight(),
                mapping.versionNo(),
                mapping.supersedesId(),
                mapping.effectiveFrom(),
                mapping.changeReason());
    }
}
