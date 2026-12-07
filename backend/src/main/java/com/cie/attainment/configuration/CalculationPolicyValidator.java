package com.cie.attainment.configuration;

import com.cie.attainment.common.error.ApiErrorDetail;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.common.error.ValidationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure, stateless validator for {@link CalculationPolicyVersion} invariants.
 *
 * <p>Uses {@link BigDecimal} exclusively so weight and threshold checks never suffer binary
 * floating-point rounding drift. Mirrors every {@code CHECK} constraint on
 * {@code calculation_policy_versions} in {@code V6__policy_and_mapping_versions.sql}.</p>
 */
public final class CalculationPolicyValidator {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    private static final int MIN_DECIMALS = 0;
    private static final int MAX_DECIMALS = 6;

    private CalculationPolicyValidator() {
    }

    /** Throws the first failing invariant as a typed {@link PolicyException} or {@link ValidationException}. */
    public static void requireValid(CalculationPolicyVersion policy) {
        List<ApiErrorDetail> weightIssues = validateWeights(policy);
        if (!weightIssues.isEmpty()) {
            throw new PolicyException(
                    ErrorCode.POLICY_WEIGHTS_INVALID,
                    "Policy weights are invalid.",
                    weightIssues);
        }

        List<ApiErrorDetail> thresholdIssues = validateThresholds(policy);
        if (!thresholdIssues.isEmpty()) {
            throw new PolicyException(
                    ErrorCode.POLICY_THRESHOLDS_UNORDERED,
                    "Policy thresholds are invalid or out of order.",
                    thresholdIssues);
        }

        List<ApiErrorDetail> otherIssues = validateRemaining(policy);
        if (!otherIssues.isEmpty()) {
            throw new ValidationException(otherIssues.get(0).field(), otherIssues.get(0).message());
        }
    }

    /** Collects every validation issue without throwing, for pre-approval policy inspection. */
    public static List<ApiErrorDetail> collectIssues(CalculationPolicyVersion policy) {
        List<ApiErrorDetail> all = new ArrayList<>();
        all.addAll(validateWeights(policy));
        all.addAll(validateThresholds(policy));
        all.addAll(validateRemaining(policy));
        return List.copyOf(all);
    }

    private static List<ApiErrorDetail> validateWeights(CalculationPolicyVersion policy) {
        List<ApiErrorDetail> issues = new ArrayList<>();
        checkWeightPair(
                issues,
                "formativeWeight",
                policy.formativeWeight(),
                "summativeWeight",
                policy.summativeWeight(),
                "Formative and summative weights must be non-negative and sum to 100.");
        checkWeightPair(
                issues,
                "directWeight",
                policy.directWeight(),
                "indirectWeight",
                policy.indirectWeight(),
                "Direct and indirect weights must be non-negative and sum to 100.");
        return issues;
    }

    private static void checkWeightPair(
            List<ApiErrorDetail> issues,
            String firstField,
            BigDecimal first,
            String secondField,
            BigDecimal second,
            String pairMessage) {

        boolean validFirst = isPercentage(first);
        boolean validSecond = isPercentage(second);
        if (!validFirst) {
            issues.add(new ApiErrorDetail(
                    firstField,
                    ErrorCode.POLICY_WEIGHTS_INVALID.name(),
                    firstField + " must be between 0.00 and 100.00.",
                    first));
        }
        if (!validSecond) {
            issues.add(new ApiErrorDetail(
                    secondField,
                    ErrorCode.POLICY_WEIGHTS_INVALID.name(),
                    secondField + " must be between 0.00 and 100.00.",
                    second));
        }
        if (validFirst && validSecond && first.add(second).compareTo(ONE_HUNDRED) != 0) {
            issues.add(new ApiErrorDetail(
                    firstField,
                    ErrorCode.POLICY_WEIGHTS_INVALID.name(),
                    pairMessage,
                    first + " + " + second));
        }
    }

    private static List<ApiErrorDetail> validateThresholds(CalculationPolicyVersion policy) {
        List<ApiErrorDetail> issues = new ArrayList<>();
        BigDecimal t1 = policy.thresholdLevel1();
        BigDecimal t2 = policy.thresholdLevel2();
        BigDecimal t3 = policy.thresholdLevel3();

        boolean valid1 = isPercentage(t1);
        boolean valid2 = isPercentage(t2);
        boolean valid3 = isPercentage(t3);
        if (!valid1) {
            issues.add(new ApiErrorDetail(
                    "thresholdLevel1",
                    ErrorCode.POLICY_THRESHOLDS_UNORDERED.name(),
                    "thresholdLevel1 must be between 0.00 and 100.00.",
                    t1));
        }
        if (!valid2) {
            issues.add(new ApiErrorDetail(
                    "thresholdLevel2",
                    ErrorCode.POLICY_THRESHOLDS_UNORDERED.name(),
                    "thresholdLevel2 must be between 0.00 and 100.00.",
                    t2));
        }
        if (!valid3) {
            issues.add(new ApiErrorDetail(
                    "thresholdLevel3",
                    ErrorCode.POLICY_THRESHOLDS_UNORDERED.name(),
                    "thresholdLevel3 must be between 0.00 and 100.00.",
                    t3));
        }
        if (valid1 && valid2 && valid3 && (t1.compareTo(t2) >= 0 || t2.compareTo(t3) >= 0)) {
            issues.add(new ApiErrorDetail(
                    "thresholdLevel1",
                    ErrorCode.POLICY_THRESHOLDS_UNORDERED.name(),
                    "Thresholds must satisfy thresholdLevel1 < thresholdLevel2 < thresholdLevel3.",
                    t1 + ", " + t2 + ", " + t3));
        }
        return issues;
    }

    private static List<ApiErrorDetail> validateRemaining(CalculationPolicyVersion policy) {
        List<ApiErrorDetail> issues = new ArrayList<>();
        if (policy.versionName() == null || policy.versionName().isBlank()) {
            issues.add(new ApiErrorDetail(
                    "versionName",
                    ErrorCode.REQUIRED_FIELD_MISSING.name(),
                    "versionName must not be blank.",
                    policy.versionName()));
        }
        if (!isPercentage(policy.targetStudentScorePct())) {
            issues.add(new ApiErrorDetail(
                    "targetStudentScorePct",
                    ErrorCode.VALIDATION_FAILED.name(),
                    "targetStudentScorePct must be between 0.00 and 100.00.",
                    policy.targetStudentScorePct()));
        }
        if (policy.roundingMode() == null) {
            issues.add(new ApiErrorDetail(
                    "roundingMode",
                    ErrorCode.REQUIRED_FIELD_MISSING.name(),
                    "roundingMode is required.",
                    null));
        } else if (policy.roundingMode() != PolicyRoundingMode.ROUNDUP) {
            issues.add(new ApiErrorDetail(
                    "roundingMode",
                    ErrorCode.VALIDATION_FAILED.name(),
                    "roundingMode must be ROUNDUP: it is the confirmed Excel ROUNDUP parity rule.",
                    policy.roundingMode()));
        }
        if (policy.roundingDecimals() < MIN_DECIMALS || policy.roundingDecimals() > MAX_DECIMALS) {
            issues.add(new ApiErrorDetail(
                    "roundingDecimals",
                    ErrorCode.VALIDATION_FAILED.name(),
                    "roundingDecimals must be between 0 and 6.",
                    policy.roundingDecimals()));
        }
        requireRule(issues, "missingMarkRule", policy.missingMarkRule());
        requireRule(issues, "absentMarkRule", policy.absentMarkRule());
        requireRule(issues, "withheldMarkRule", policy.withheldMarkRule());
        requireRule(issues, "exemptMarkRule", policy.exemptMarkRule());
        requireRule(issues, "poPsoCombineRule", policy.poPsoCombineRule());
        requireRule(issues, "coAverageBlankRule", policy.coAverageBlankRule());

        if (policy.effectiveFrom() == null) {
            issues.add(new ApiErrorDetail(
                    "effectiveFrom",
                    ErrorCode.REQUIRED_FIELD_MISSING.name(),
                    "effectiveFrom is required.",
                    null));
        } else if (policy.effectiveTo() != null
                && !policy.effectiveTo().isAfter(policy.effectiveFrom())) {
            issues.add(new ApiErrorDetail(
                    "effectiveTo",
                    ErrorCode.VALIDATION_FAILED.name(),
                    "effectiveTo must be after effectiveFrom.",
                    policy.effectiveTo()));
        }
        return issues;
    }

    private static void requireRule(List<ApiErrorDetail> issues, String field, Object value) {
        if (value == null) {
            issues.add(new ApiErrorDetail(
                    field,
                    ErrorCode.REQUIRED_FIELD_MISSING.name(),
                    field + " is required.",
                    null));
        }
    }

    private static boolean isPercentage(BigDecimal value) {
        return value != null
                && value.compareTo(ZERO) >= 0
                && value.compareTo(ONE_HUNDRED) <= 0;
    }
}
