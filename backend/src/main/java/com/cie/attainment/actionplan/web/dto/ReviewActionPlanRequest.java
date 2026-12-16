package com.cie.attainment.actionplan.web.dto;

import com.cie.attainment.actionplan.ActionPlanReviewDecision;
import jakarta.validation.constraints.NotNull;

public record ReviewActionPlanRequest(
        @NotNull ActionPlanReviewDecision decision,
        String comments) {
}
