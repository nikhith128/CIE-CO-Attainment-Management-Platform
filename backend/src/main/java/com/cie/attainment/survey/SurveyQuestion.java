package com.cie.attainment.survey;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain record for {@code survey_questions} ({@code V4}). */
public record SurveyQuestion(
        UUID id,
        UUID templateId,
        int sequenceNo,
        String questionText,
        SurveyQuestionType questionType,
        UUID courseOutcomeId,
        List<String> options,
        boolean required,
        List<Integer> countedRatingValues,
        boolean includeInAttainment,
        Instant createdAt,
        Instant updatedAt) {
}
