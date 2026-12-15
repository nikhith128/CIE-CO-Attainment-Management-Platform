package com.cie.attainment.course.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Request payload to declaratively update a course's CO-to-PO/PSO mapping matrix. */
public record SaveCoPoMappingsRequest(@NotNull @Valid List<MappingEntry> mappings) {

    public record MappingEntry(
            @NotNull UUID courseOutcomeId,
            UUID programOutcomeId,
            UUID programSpecificOutcomeId,
            @Min(0) @Max(3) int strength,
            @Size(max = 500) String changeReason) {
    }
}
