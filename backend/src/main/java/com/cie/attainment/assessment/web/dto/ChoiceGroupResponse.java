package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.QuestionChoiceGroup;
import com.cie.attainment.assessment.SelectionRule;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;

/** Response view of a {@link QuestionChoiceGroup}. */
public record ChoiceGroupResponse(
        UUID id,
        UUID assessmentId,
        int groupNo,
        String groupName,
        SelectionRule selectionRule,
        Integer pickCount,
        JsonNode ruleDefinition,
        String instructions,
        Instant createdAt,
        Instant updatedAt) {

    public static ChoiceGroupResponse from(QuestionChoiceGroup group, ObjectMapper objectMapper) {
        JsonNode ruleNode;
        try {
            ruleNode = objectMapper.readTree(
                    group.ruleDefinitionJson() == null ? "{}" : group.ruleDefinitionJson());
        } catch (Exception ex) {
            ruleNode = objectMapper.createObjectNode();
        }
        return new ChoiceGroupResponse(
                group.id(),
                group.assessmentId(),
                group.groupNo(),
                group.groupName(),
                group.selectionRule(),
                group.pickCount(),
                ruleNode,
                group.instructions(),
                group.createdAt(),
                group.updatedAt());
    }
}
