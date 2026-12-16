package com.cie.attainment.actionplan;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Domain record for {@code action_plan_actions} ({@code V8__action_plans_and_snapshots.sql}). */
public record ActionPlanAction(
        UUID id,
        UUID actionPlanId,
        int sequenceNo,
        String actionText,
        UUID ownerUserId,
        LocalDate dueDate,
        ActionItemStatus status,
        String actionTaken,
        String changeObserved,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt) {
}
