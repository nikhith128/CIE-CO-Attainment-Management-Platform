package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.AssessmentCategory;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Request payload to create an assessment offering under a course. */
public record CreateAssessmentRequest(
        @NotNull UUID academicYearId,
        @NotNull UUID semesterId,
        UUID sectionId,
        UUID configId,
        UUID parentAssessmentId,
        @Size(max = 50) String assessmentType,
        AssessmentCategory assessmentCategory,
        @NotBlank @Size(max = 150) String assessmentName,
        @Size(max = 50) String componentLabel,
        LocalDate assessmentDate,
        BigDecimal maxMarks,
        BigDecimal weightage,
        JsonNode choiceRule) {
}
