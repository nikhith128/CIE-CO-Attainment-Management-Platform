package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.SelectionRule;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Declarative replacement payload for an assessment's choice groups. */
public record SaveChoiceGroupsRequest(@NotNull @Valid List<GroupItem> groups) {

    public record GroupItem(
            UUID id,
            @Min(1) int groupNo,
            @NotBlank @Size(max = 100) String groupName,
            @NotNull SelectionRule selectionRule,
            Integer pickCount,
            JsonNode ruleDefinition,
            String instructions) {
    }
}
