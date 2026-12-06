package com.cie.attainment.configuration;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Versioned calculation policy row from {@code calculation_policy_versions}.
 *
 * <p>This record holds configuration parameters only. No attainment calculation formulas live in
 * Member 1; once approved, numerical and rule fields are frozen by both the service and the
 * database trigger {@code protect_approved_policy}.</p>
 */
public record CalculationPolicyVersion(
        UUID id,
        UUID institutionId,
        int versionNo,
        String versionName,
        PolicyStatus status,
        BigDecimal formativeWeight,
        BigDecimal summativeWeight,
        BigDecimal directWeight,
        BigDecimal indirectWeight,
        BigDecimal targetStudentScorePct,
        BigDecimal thresholdLevel1,
        BigDecimal thresholdLevel2,
        BigDecimal thresholdLevel3,
        PolicyRoundingMode roundingMode,
        int roundingDecimals,
        MarkInclusionRule missingMarkRule,
        MarkInclusionRule absentMarkRule,
        MarkInclusionRule withheldMarkRule,
        MarkInclusionRule exemptMarkRule,
        Map<String, Object> summativeSource,
        PoPsoCombineRule poPsoCombineRule,
        CoAverageBlankRule coAverageBlankRule,
        Map<String, Object> parameters,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        UUID approvedBy,
        Instant approvedAt,
        String notes,
        Instant createdAt,
        Instant updatedAt) {
}
