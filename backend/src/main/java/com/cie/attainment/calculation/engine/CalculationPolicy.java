package com.cie.attainment.calculation.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable calculation policy snapshot consumed by {@link CalculationEngine}.
 *
 * <p>All open academic rules (mark inclusion for missing/absent/withheld/exempt, summative source
 * and maximum, CO blank-average handling, assignment contribution, and CES Q6/CO mapping rules) are
 * passed explicitly via this record rather than hard-coded in the engine.</p>
 */
public record CalculationPolicy(
        UUID policyVersionId,
        String versionLabel,
        BigDecimal at1,
        BigDecimal at2,
        BigDecimal at3,
        BigDecimal at4,
        BigDecimal targetStudentScorePct,
        BigDecimal ax1,
        BigDecimal ax2,
        BigDecimal ax3,
        int scale,
        RoundingMode roundingMode,
        MarkInclusionRuleType missingMarkRule,
        MarkInclusionRuleType absentMarkRule,
        MarkInclusionRuleType withheldMarkRule,
        MarkInclusionRuleType exemptMarkRule,
        SummativeSourceConfig summativeSource,
        CoAverageBlankRuleType coAverageBlankRule,
        boolean includeAssignmentsInCie,
        SurveyPolicyConfig surveyPolicyConfig) {

    public CalculationPolicy {
        Objects.requireNonNull(policyVersionId, "policyVersionId is required");
        Objects.requireNonNull(versionLabel, "versionLabel is required");
        Objects.requireNonNull(at1, "at1 is required");
        Objects.requireNonNull(at2, "at2 is required");
        Objects.requireNonNull(at3, "at3 is required");
        Objects.requireNonNull(at4, "at4 is required");
        Objects.requireNonNull(targetStudentScorePct, "targetStudentScorePct is required");
        Objects.requireNonNull(ax1, "ax1 is required");
        Objects.requireNonNull(ax2, "ax2 is required");
        Objects.requireNonNull(ax3, "ax3 is required");
        Objects.requireNonNull(roundingMode, "roundingMode is required");
        Objects.requireNonNull(missingMarkRule, "missingMarkRule is required");
        Objects.requireNonNull(absentMarkRule, "absentMarkRule is required");
        Objects.requireNonNull(withheldMarkRule, "withheldMarkRule is required");
        Objects.requireNonNull(exemptMarkRule, "exemptMarkRule is required");
        Objects.requireNonNull(coAverageBlankRule, "coAverageBlankRule is required");
    }

    public enum MarkInclusionRuleType {
        EXCLUDE_FROM_DENOMINATOR,
        COUNT_AS_ZERO
    }

    public enum CoAverageBlankRuleType {
        EXCLUDE_BLANK,
        COUNT_AS_ZERO
    }

    public enum CesQ6RuleType {
        UNSPECIFIED,
        ALL_RATINGS,
        POSITIVE_ONLY
    }

    public enum CesCoAggregationType {
        UNSPECIFIED,
        MEAN,
        WEIGHTED_MEAN,
        MAX
    }

    /**
     * Explicit summative source configuration (e.g. {@code CIE_I_SEE}, max 50) read from policy
     * configuration rather than hard-coded.
     */
    public record SummativeSourceConfig(
            String sourceCode,
            String assessmentType,
            BigDecimal maxMarks,
            boolean applyCourseWide) {
    }

    /**
     * Optional CES indirect policy configuration; indirect CO attainment stays {@code null} unless
     * {@code indirectEnabled} is true and approved survey/mapping data are supplied.
     */
    public record SurveyPolicyConfig(
            boolean indirectEnabled,
            CesQ6RuleType q6Rule,
            CesCoAggregationType coAggregation,
            BigDecimal minResponseRatePct) {

        public SurveyPolicyConfig(
                boolean indirectEnabled,
                CesQ6RuleType q6Rule,
                CesCoAggregationType coAggregation) {
            this(indirectEnabled, q6Rule, coAggregation, BigDecimal.ZERO);
        }

        public static SurveyPolicyConfig disabled() {
            return new SurveyPolicyConfig(
                    false, CesQ6RuleType.UNSPECIFIED, CesCoAggregationType.UNSPECIFIED, BigDecimal.ZERO);
        }
    }
}
