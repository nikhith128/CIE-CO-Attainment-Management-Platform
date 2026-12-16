package com.cie.attainment.actionplan.web.dto;

import com.cie.attainment.actionplan.ActionPlan;
import com.cie.attainment.actionplan.ActionPlanService.ActionPlanDetails;
import com.cie.attainment.actionplan.ActionPlanStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ActionPlanResponse(
        UUID id,
        UUID institutionId,
        UUID departmentId,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID courseOutcomeId,
        UUID programOutcomeId,
        UUID previousPlanId,
        UUID calculationRunId,
        String title,
        BigDecimal targetValue,
        BigDecimal attainedValue,
        BigDecimal gapValue,
        String observation,
        ActionPlanStatus status,
        UUID authorUserId,
        UUID reviewerUserId,
        Instant reviewedAt,
        String reviewComments,
        boolean aiGenerated,
        Map<String, Object> sourceMetrics,
        Map<String, Object> aiMetadata,
        Instant createdAt,
        Instant updatedAt,
        List<ActionPlanActionResponse> actions) {

    public static ActionPlanResponse from(ActionPlan p) {
        return from(p, List.of());
    }

    public static ActionPlanResponse from(ActionPlanDetails d) {
        return from(d.plan(), d.actions().stream().map(ActionPlanActionResponse::from).toList());
    }

    private static ActionPlanResponse from(ActionPlan p, List<ActionPlanActionResponse> actions) {
        return new ActionPlanResponse(
                p.id(), p.institutionId(), p.departmentId(), p.courseId(),
                p.academicYearId(), p.semesterId(), p.courseOutcomeId(), p.programOutcomeId(),
                p.previousPlanId(), p.calculationRunId(), p.title(),
                p.targetValue(), p.attainedValue(), p.gapValue(), p.observation(),
                p.status(), p.authorUserId(), p.reviewerUserId(), p.reviewedAt(), p.reviewComments(),
                p.aiGenerated(), p.sourceMetrics(), p.aiMetadata(),
                p.createdAt(), p.updatedAt(), actions);
    }
}
