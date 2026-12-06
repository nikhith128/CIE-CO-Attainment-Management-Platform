package com.cie.attainment.configuration.web.dto;

import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/** Calculation-policy representation returned by {@code /api/calculation-policies}. */
public record CalculationPolicyResponse(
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

    public static CalculationPolicyResponse from(CalculationPolicyVersion policy) {
        return new CalculationPolicyResponse(
                policy.id(),
                policy.institutionId(),
                policy.versionNo(),
                policy.versionName(),
                policy.status(),
                policy.formativeWeight(),
                policy.summativeWeight(),
                policy.directWeight(),
                policy.indirectWeight(),
                policy.targetStudentScorePct(),
                policy.thresholdLevel1(),
                policy.thresholdLevel2(),
                policy.thresholdLevel3(),
                policy.roundingMode(),
                policy.roundingDecimals(),
                policy.missingMarkRule(),
                policy.absentMarkRule(),
                policy.withheldMarkRule(),
                policy.exemptMarkRule(),
                policy.summativeSource(),
                policy.poPsoCombineRule(),
                policy.coAverageBlankRule(),
                policy.parameters(),
                policy.effectiveFrom(),
                policy.effectiveTo(),
                policy.approvedBy(),
                policy.approvedAt(),
                policy.notes(),
                policy.createdAt(),
                policy.updatedAt());
    }
}
