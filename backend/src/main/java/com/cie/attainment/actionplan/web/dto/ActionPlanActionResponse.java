package com.cie.attainment.actionplan.web.dto;

import com.cie.attainment.actionplan.ActionItemStatus;
import com.cie.attainment.actionplan.ActionPlanAction;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ActionPlanActionResponse(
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

    public static ActionPlanActionResponse from(ActionPlanAction a) {
        return new ActionPlanActionResponse(
                a.id(), a.actionPlanId(), a.sequenceNo(), a.actionText(), a.ownerUserId(),
                a.dueDate(), a.status(), a.actionTaken(), a.changeObserved(),
                a.completedAt(), a.createdAt(), a.updatedAt());
    }
}
