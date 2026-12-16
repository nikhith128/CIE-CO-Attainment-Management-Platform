package com.cie.attainment.survey;

import java.time.Instant;
import java.util.UUID;

/** Domain record for {@code survey_responses} ({@code V4}). */
public record SurveyResponseAnswer(
        UUID id,
        UUID templateId,
        UUID surveyQuestionId,
        UUID submissionId,
        UUID studentId,
        Integer ratingValue,
        String textValue,
        String choiceValue,
        Instant submittedAt) {
}
