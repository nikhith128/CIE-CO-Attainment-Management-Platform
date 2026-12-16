package com.cie.attainment.actionplan.web.dto;

import com.cie.attainment.actionplan.ActionItemStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.UUID;

public record AddActionItemRequest(
        @Min(1) int sequenceNo,
        @NotBlank String actionText,
        UUID ownerUserId,
        LocalDate dueDate,
        ActionItemStatus status,
        String actionTaken,
        String changeObserved) {
}
