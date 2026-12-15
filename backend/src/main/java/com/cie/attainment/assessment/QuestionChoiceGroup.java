package com.cie.attainment.assessment;

import java.time.Instant;
import java.util.UUID;

/** Choice-group row from {@code question_choice_groups}. */
public record QuestionChoiceGroup(
        UUID id,
        UUID assessmentId,
        int groupNo,
        String groupName,
        SelectionRule selectionRule,
        Integer pickCount,
        String ruleDefinitionJson,
        String instructions,
        Instant createdAt,
        Instant updatedAt) {
}
