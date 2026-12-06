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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Body of {@code POST /api/calculation-policies}.
 *
 * <p>All weights, thresholds, rounding and mark-handling rules are explicit rather than defaulted
 * by the API so pending academic policy choices cannot be assumed silently.</p>
 */
public record CreateCalculationPolicyRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 120, message = "must be at most 120 characters")
        String versionName,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal formativeWeight,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal summativeWeight,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal directWeight,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal indirectWeight,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal targetStudentScorePct,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal thresholdLevel1,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal thresholdLevel2,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal thresholdLevel3,

        @NotNull(message = "must not be null")
        PolicyRoundingMode roundingMode,

        @NotNull(message = "must not be null")
        @Min(value = 0, message = "must be between 0 and 6")
        @Max(value = 6, message = "must be between 0 and 6")
        Integer roundingDecimals,

        @NotNull(message = "must not be null")
        MarkInclusionRule missingMarkRule,

        @NotNull(message = "must not be null")
        MarkInclusionRule absentMarkRule,

        @NotNull(message = "must not be null")
        MarkInclusionRule withheldMarkRule,

        @NotNull(message = "must not be null")
        MarkInclusionRule exemptMarkRule,

        Map<String, Object> summativeSource,

        @NotNull(message = "must not be null")
        PoPsoCombineRule poPsoCombineRule,

        @NotNull(message = "must not be null")
        CoAverageBlankRule coAverageBlankRule,

        Map<String, Object> parameters,

        @NotNull(message = "must not be null")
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
