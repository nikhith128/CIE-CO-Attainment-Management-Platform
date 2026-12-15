package com.cie.attainment.assessment.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Request payload to declaratively replace active question-to-CO mappings for an assessment. */
public record SaveQuestionCoMappingsRequest(@NotNull @Valid List<MappingItem> mappings) {

    public record MappingItem(
            @NotNull UUID questionId,
            @NotNull UUID courseOutcomeId,
            @NotNull @DecimalMin("0.001") BigDecimal mappingWeight,
            @Size(max = 500) String changeReason) {
    }
}
