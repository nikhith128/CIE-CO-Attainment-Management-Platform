package com.cie.attainment.assessment.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** Request payload to create an assessment question. */
public record CreateAssessmentQuestionRequest(
        UUID choiceGroupId,
        @Size(max = 30) String optionKey,
        @Min(1) int sequenceNo,
        @NotBlank @Size(max = 30) String questionLabel,
        Integer mainQuestionNo,
        @Size(max = 20) String subLabel,
        String questionText,
        @NotNull @DecimalMin("0.01") BigDecimal maxMarks) {
}
