package com.cie.attainment.survey.web.dto;

import com.cie.attainment.survey.SurveyQuestionType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;

public record SurveyQuestionRequest(
        @Min(1) int sequenceNo,
        @NotBlank String questionText,
        SurveyQuestionType questionType,
        UUID courseOutcomeId,
        List<String> options,
        Boolean required,
        List<Integer> countedRatingValues,
        Boolean includeInAttainment) {
}
