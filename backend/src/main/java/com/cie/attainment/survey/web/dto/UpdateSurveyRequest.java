package com.cie.attainment.survey.web.dto;

import com.cie.attainment.survey.SurveyAnonymityMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record UpdateSurveyRequest(
        @NotBlank String name,
        String description,
        SurveyAnonymityMode anonymityMode,
        List<Map<String, Object>> ratingScale,
        Instant opensAt,
        Instant closesAt,
        @Valid List<SurveyQuestionRequest> questions) {
}
