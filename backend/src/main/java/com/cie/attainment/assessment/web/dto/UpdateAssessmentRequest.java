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

/** Request payload to update a mutable assessment. */
public record UpdateAssessmentRequest(
        UUID sectionId,
        UUID parentAssessmentId,
        @NotBlank @Size(max = 50) String assessmentType,
        @NotNull AssessmentCategory assessmentCategory,
        @NotBlank @Size(max = 150) String assessmentName,
        @Size(max = 50) String componentLabel,
        LocalDate assessmentDate,
        @NotNull @DecimalMin("0.01") BigDecimal maxMarks,
        BigDecimal weightage,
        JsonNode choiceRule) {
}
