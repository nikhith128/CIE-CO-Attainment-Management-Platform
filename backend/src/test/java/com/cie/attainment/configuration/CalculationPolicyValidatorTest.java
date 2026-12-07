package com.cie.attainment.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.common.error.ApiErrorDetail;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.common.error.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CalculationPolicyValidatorTest {

    @Test
    void acceptsValidPolicyConfiguration() {
        assertThatCode(() -> CalculationPolicyValidator.requireValid(validDraft()))
                .doesNotThrowAnyException();
        assertThat(CalculationPolicyValidator.collectIssues(validDraft())).isEmpty();
    }

    @Test
    void rejectsWeightsThatDoNotSumTo100OrAreNegative() {
        CalculationPolicyVersion badFormative = withWeights(
                new BigDecimal("60.00"), new BigDecimal("50.00"),
                new BigDecimal("90.00"), new BigDecimal("10.00"));
        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(badFormative))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_WEIGHTS_INVALID);

        CalculationPolicyVersion negativeDirect = withWeights(
                new BigDecimal("50.00"), new BigDecimal("50.00"),
                new BigDecimal("-5.00"), new BigDecimal("105.00"));
        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(negativeDirect))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_WEIGHTS_INVALID);
    }

    @Test
    void rejectsUnorderedOrOutOfRangeThresholds() {
        CalculationPolicyVersion unordered = withThresholds(
                new BigDecimal("60.00"), new BigDecimal("50.00"), new BigDecimal("70.00"));
        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(unordered))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_THRESHOLDS_UNORDERED);

        CalculationPolicyVersion above100 = withThresholds(
                new BigDecimal("50.00"), new BigDecimal("60.00"), new BigDecimal("101.00"));
        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(above100))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_THRESHOLDS_UNORDERED);
    }

    @Test
    void rejectsEqualThresholdsBecauseTheyCreateAnEmptyLevelBand() {
        CalculationPolicyVersion equal = withThresholds(
                new BigDecimal("50.00"), new BigDecimal("50.00"), new BigDecimal("70.00"));
        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(equal))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_THRESHOLDS_UNORDERED);
    }

    @Test
    void rejectsRoundingModesOtherThanRoundUp() {
        CalculationPolicyVersion halfUp = withRounding(PolicyRoundingMode.ROUND_HALF_UP);
        List<ApiErrorDetail> issues = CalculationPolicyValidator.collectIssues(halfUp);
        assertThat(issues).extracting(ApiErrorDetail::field).contains("roundingMode");
        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(halfUp))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsInvalidDatesAndRoundingDecimalsAndCollectsMultipleIssues() {
        CalculationPolicyVersion base = validDraft();
        CalculationPolicyVersion badDates = new CalculationPolicyVersion(
                base.id(), base.institutionId(), base.versionNo(), base.versionName(),
                base.status(), base.formativeWeight(), base.summativeWeight(),
                base.directWeight(), base.indirectWeight(), base.targetStudentScorePct(),
                base.thresholdLevel1(), base.thresholdLevel2(), base.thresholdLevel3(),
                base.roundingMode(), 7, base.missingMarkRule(), base.absentMarkRule(),
                base.withheldMarkRule(), base.exemptMarkRule(), base.summativeSource(),
                base.poPsoCombineRule(), base.coAverageBlankRule(), base.parameters(),
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 1),
                null, null, null, null, null);

        assertThatThrownBy(() -> CalculationPolicyValidator.requireValid(badDates))
                .isInstanceOf(ValidationException.class);

        List<ApiErrorDetail> issues = CalculationPolicyValidator.collectIssues(badDates);
        assertThat(issues).extracting(ApiErrorDetail::field)
                .contains("roundingDecimals", "effectiveTo");
    }

    private static CalculationPolicyVersion validDraft() {
        return new CalculationPolicyVersion(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "2026-27 Policy",
                PolicyStatus.DRAFT,
                new BigDecimal("50.00"),
                new BigDecimal("50.00"),
                new BigDecimal("90.00"),
                new BigDecimal("10.00"),
                new BigDecimal("60.00"),
                new BigDecimal("50.00"),
                new BigDecimal("60.00"),
                new BigDecimal("70.00"),
                PolicyRoundingMode.ROUNDUP,
                2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of("source", "CIE_I_SEE", "max_marks", 50),
                PoPsoCombineRule.SEPARATE,
                CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(),
                LocalDate.of(2026, 8, 1),
                null,
                null,
                null,
                null,
                null,
                null);
    }

    private static CalculationPolicyVersion withWeights(
            BigDecimal formative, BigDecimal summative, BigDecimal direct, BigDecimal indirect) {
        CalculationPolicyVersion base = validDraft();
        return new CalculationPolicyVersion(
                base.id(), base.institutionId(), base.versionNo(), base.versionName(),
                base.status(), formative, summative, direct, indirect,
                base.targetStudentScorePct(), base.thresholdLevel1(), base.thresholdLevel2(),
                base.thresholdLevel3(), base.roundingMode(), base.roundingDecimals(),
                base.missingMarkRule(), base.absentMarkRule(), base.withheldMarkRule(),
                base.exemptMarkRule(), base.summativeSource(), base.poPsoCombineRule(),
                base.coAverageBlankRule(), base.parameters(), base.effectiveFrom(),
                base.effectiveTo(), null, null, null, null, null);
    }

    private static CalculationPolicyVersion withThresholds(
            BigDecimal t1, BigDecimal t2, BigDecimal t3) {
        CalculationPolicyVersion base = validDraft();
        return new CalculationPolicyVersion(
                base.id(), base.institutionId(), base.versionNo(), base.versionName(),
                base.status(), base.formativeWeight(), base.summativeWeight(),
                base.directWeight(), base.indirectWeight(), base.targetStudentScorePct(),
                t1, t2, t3, base.roundingMode(), base.roundingDecimals(),
                base.missingMarkRule(), base.absentMarkRule(), base.withheldMarkRule(),
                base.exemptMarkRule(), base.summativeSource(), base.poPsoCombineRule(),
                base.coAverageBlankRule(), base.parameters(), base.effectiveFrom(),
                base.effectiveTo(), null, null, null, null, null);
    }

    private static CalculationPolicyVersion withRounding(PolicyRoundingMode roundingMode) {
        CalculationPolicyVersion base = validDraft();
        return new CalculationPolicyVersion(
                base.id(), base.institutionId(), base.versionNo(), base.versionName(),
                base.status(), base.formativeWeight(), base.summativeWeight(),
                base.directWeight(), base.indirectWeight(), base.targetStudentScorePct(),
                base.thresholdLevel1(), base.thresholdLevel2(), base.thresholdLevel3(),
                roundingMode, base.roundingDecimals(),
                base.missingMarkRule(), base.absentMarkRule(), base.withheldMarkRule(),
                base.exemptMarkRule(), base.summativeSource(), base.poPsoCombineRule(),
                base.coAverageBlankRule(), base.parameters(), base.effectiveFrom(),
                base.effectiveTo(), null, null, null, null, null);
    }
}
