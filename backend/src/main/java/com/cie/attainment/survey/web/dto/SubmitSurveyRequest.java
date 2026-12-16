package com.cie.attainment.survey.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record SubmitSurveyRequest(@NotEmpty @Valid List<AnswerRequest> answers) {

    public record AnswerRequest(
            @NotNull UUID questionId,
            Integer ratingValue,
            String textValue,
            String choiceValue) {
    }
}
