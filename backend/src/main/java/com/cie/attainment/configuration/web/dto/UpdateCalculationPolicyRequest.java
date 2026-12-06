package com.cie.attainment.configuration.web.dto;

import com.cie.attainment.configuration.CalculationPolicyService;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** Body of {@code PATCH /api/calculation-policies/{policyId}} for {@code DRAFT} versions. */
public record UpdateCalculationPolicyRequest(
        @Size(max = 120, message = "must be at most 120 characters")
        String versionName,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal formativeWeight,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal summativeWeight,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal directWeight,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal indirectWeight,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal targetStudentScorePct,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal thresholdLevel1,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal thresholdLevel2,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal thresholdLevel3,

        PolicyRoundingMode roundingMode,

        @Min(value = 0, message = "must be between 0 and 6")
        @Max(value = 6, message = "must be between 0 and 6")
        Integer roundingDecimals,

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

        @Size(max = 2000, message = "must be at most 2000 characters")
        String notes) {

    public CalculationPolicyService.PolicyDraftCommand toCommand() {
        return new CalculationPolicyService.PolicyDraftCommand(
                versionName,
                formativeWeight,
                summativeWeight,
                directWeight,
                indirectWeight,
                targetStudentScorePct,
                thresholdLevel1,
                thresholdLevel2,
                thresholdLevel3,
                roundingMode,
                roundingDecimals,
                missingMarkRule,
                absentMarkRule,
                withheldMarkRule,
                exemptMarkRule,
                summativeSource,
                poPsoCombineRule,
                coAverageBlankRule,
                parameters,
                effectiveFrom,
                effectiveTo,
                notes);
    }
}
