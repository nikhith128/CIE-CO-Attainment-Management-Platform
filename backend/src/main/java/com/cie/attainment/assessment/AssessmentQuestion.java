package com.cie.attainment.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Question row from {@code assessment_questions}. */
public record AssessmentQuestion(
        UUID id,
        UUID assessmentId,
        UUID choiceGroupId,
        String optionKey,
        int sequenceNo,
        String questionLabel,
        Integer mainQuestionNo,
        String subLabel,
        String questionText,
        BigDecimal maxMarks,
        Instant createdAt,
        Instant updatedAt) {
}
