package com.cie.attainment.actionplan;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Domain record for {@code action_plans} ({@code V8__action_plans_and_snapshots.sql}). */
public record ActionPlan(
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
        Instant updatedAt) {
}
