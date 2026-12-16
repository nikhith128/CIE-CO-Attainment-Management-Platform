package com.cie.attainment.survey.web.dto;

import com.cie.attainment.survey.SurveyAnonymityMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CreateSurveyRequest(
        UUID parentTemplateId,
        @NotNull UUID academicYearId,
        UUID semesterId,
        UUID sectionId,
        @NotBlank String name,
        String description,
        SurveyAnonymityMode anonymityMode,
        List<Map<String, Object>> ratingScale,
        Instant opensAt,
        Instant closesAt,
        @Valid List<SurveyQuestionRequest> questions) {
}
