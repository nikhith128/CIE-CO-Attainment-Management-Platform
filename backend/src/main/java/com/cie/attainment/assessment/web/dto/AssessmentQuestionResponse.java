package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.AssessmentQuestion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Response view of an {@link AssessmentQuestion}. */
public record AssessmentQuestionResponse(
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

    public static AssessmentQuestionResponse from(AssessmentQuestion q) {
        return new AssessmentQuestionResponse(
                q.id(),
                q.assessmentId(),
                q.choiceGroupId(),
                q.optionKey(),
                q.sequenceNo(),
                q.questionLabel(),
                q.mainQuestionNo(),
                q.subLabel(),
                q.questionText(),
                q.maxMarks(),
                q.createdAt(),
                q.updatedAt());
    }
}
