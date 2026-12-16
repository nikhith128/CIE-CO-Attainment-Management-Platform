package com.cie.attainment.configuration.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CreateCourseAssessmentSchemeRequest(
        UUID courseId,
        @NotBlank String courseType,
        @NotBlank String schemeName,
        @NotNull @DecimalMin("0.01") BigDecimal maxTotalMarks,
        @DecimalMin("0.00") BigDecimal minTotalMarks,
        @NotEmpty List<Map<String, Object>> components,
        Boolean active) {
}
