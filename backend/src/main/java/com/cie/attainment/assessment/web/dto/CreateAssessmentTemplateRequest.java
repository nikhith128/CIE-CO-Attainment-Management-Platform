package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.AssessmentCategory;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Request payload to create a versioned {@code assessment_config} template. */
public record CreateAssessmentTemplateRequest(
        UUID courseId,
        @NotBlank @Size(max = 120) String configName,
        @NotBlank @Size(max = 50) String assessmentType,
        AssessmentCategory assessmentCategory,
        @NotNull @DecimalMin("0.01") BigDecimal maxMarks,
        BigDecimal weightage,
        JsonNode structure,
        LocalDate effectiveFrom) {
}
