package com.cie.attainment.calculation;

import com.cie.attainment.calculation.engine.CalculationPolicy;
import com.cie.attainment.calculation.engine.CalculationPolicy.CesCoAggregationType;
import com.cie.attainment.calculation.engine.CalculationPolicy.CesQ6RuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.SummativeSourceConfig;
import com.cie.attainment.calculation.engine.CalculationPolicy.SurveyPolicyConfig;
import com.cie.attainment.calculation.engine.CieSchemeInput;
import com.cie.attainment.calculation.engine.CieSchemeInput.ComponentKind;
import com.cie.attainment.calculation.engine.CieSchemeInput.ImprovementReplacement;
import com.cie.attainment.calculation.engine.CieSchemeInput.ReplacementMode;
import com.cie.attainment.calculation.engine.CieSchemeInput.SchemeComponent;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CourseAssessmentScheme;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Maps stored configuration records ({@link CalculationPolicyVersion} and
 * {@link CourseAssessmentScheme}) to pure {@link CalculationPolicy} and {@link CieSchemeInput}
 * inputs with explicit {@code [PROVISIONAL]} defaults when policy JSON keys are omitted.
 */
final class CalculationPolicyMapper {

    private static final BigDecimal PROVISIONAL_SUMMATIVE_MAX = new BigDecimal("50");
    private static final BigDecimal PROVISIONAL_SURVEY_MIN_RATE = new BigDecimal("50");

    private CalculationPolicyMapper() {
    }

    static CalculationPolicy toEnginePolicy(CalculationPolicyVersion v) {
        Map<String, Object> summative = v.summativeSource() == null ? Map.of() : v.summativeSource();
        String sourceCode = stringOrDefault(summative.get("sourceCode"), "SEE");
        String assessmentType = stringOrDefault(summative.get("assessmentType"), "SEE");
        // [PROVISIONAL OQ-05] SEE course-wide max 50 unless explicitly overridden on the policy.
        BigDecimal summativeMax = decimalOrDefault(summative.get("maxMarks"), PROVISIONAL_SUMMATIVE_MAX);
        boolean applyCourseWide = booleanOrDefault(summative.get("applyCourseWide"), true);

        Map<String, Object> params = v.parameters() == null ? Map.of() : v.parameters();
        // [PROVISIONAL OQ-04/OQ-06/OQ-25] CES ratings 0-4 (ALL_RATINGS), simple MEAN, 50% min response rate.
        boolean indirectEnabled = booleanOrDefault(params.get("indirect_enabled"), true);
        CesQ6RuleType q6Rule = parseEnumOrDefault(
                params.get("survey_q6_rule"), CesQ6RuleType.class, CesQ6RuleType.ALL_RATINGS);
        CesCoAggregationType coAgg = parseEnumOrDefault(
                params.get("survey_co_aggregation"), CesCoAggregationType.class, CesCoAggregationType.MEAN);
        BigDecimal minResponseRate = decimalOrDefault(
                params.get("min_survey_response_rate_pct"), PROVISIONAL_SURVEY_MIN_RATE);

        SurveyPolicyConfig surveyPolicyConfig = new SurveyPolicyConfig(
                indirectEnabled, q6Rule, coAgg, minResponseRate);

        return new CalculationPolicy(
                v.id(),
                v.versionName(),
                v.formativeWeight(),
                v.summativeWeight(),
                v.directWeight(),
                v.indirectWeight(),
                v.targetStudentScorePct(),
                v.thresholdLevel1(),
                v.thresholdLevel2(),
                v.thresholdLevel3(),
                v.roundingDecimals(),
                toRoundingMode(v.roundingMode()),
                toInclusion(v.missingMarkRule()),
                toInclusion(v.absentMarkRule()),
                toInclusion(v.withheldMarkRule()),
                toInclusion(v.exemptMarkRule()),
                new SummativeSourceConfig(sourceCode, assessmentType, summativeMax, applyCourseWide),
                v.coAverageBlankRule() == null
                        ? CoAverageBlankRuleType.EXCLUDE_BLANK
                        : CoAverageBlankRuleType.valueOf(v.coAverageBlankRule().name()),
                true,
                surveyPolicyConfig);
    }

    private static RoundingMode toRoundingMode(
            com.cie.attainment.configuration.PolicyRoundingMode mode) {
        if (mode == null) {
            return RoundingMode.UP;
        }
        return switch (mode) {
            case ROUNDUP -> RoundingMode.UP;
            case ROUND_HALF_UP -> RoundingMode.HALF_UP;
            case ROUND_HALF_EVEN -> RoundingMode.HALF_EVEN;
            case TRUNCATE -> RoundingMode.DOWN;
        };
    }

    private static MarkInclusionRuleType toInclusion(
            com.cie.attainment.configuration.MarkInclusionRule rule) {
        if (rule == com.cie.attainment.configuration.MarkInclusionRule.COUNT_AS_ZERO) {
            return MarkInclusionRuleType.COUNT_AS_ZERO;
        }
        return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
    }

    static CieSchemeInput toEngineScheme(CourseAssessmentScheme s) {
        if (s == null) {
            return null;
        }
        List<SchemeComponent> mappedComponents = new ArrayList<>();
        for (Map<String, Object> raw : s.components()) {
            String code = stringOrDefault(raw.get("code"), "COMPONENT");
            String label = stringOrDefault(raw.get("label"), code);
            ComponentKind kind = parseEnumOrDefault(
                    raw.get("kind"), ComponentKind.class, ComponentKind.COMPONENT);

            List<String> types = new ArrayList<>();
            if (raw.get("assessmentTypes") instanceof Collection<?> col) {
                for (Object item : col) {
                    if (item != null && !item.toString().isBlank()) {
                        types.add(item.toString().trim());
                    }
                }
            }
            if (types.isEmpty() && raw.get("assessmentType") != null) {
                String single = raw.get("assessmentType").toString().trim();
                if (!single.isBlank()) {
                    types.add(single);
                }
            }

            String componentLabel = raw.get("componentLabel") == null
                    ? null
                    : raw.get("componentLabel").toString();
            BigDecimal maxMarks = decimalOrDefault(raw.get("maxMarks"), BigDecimal.ZERO);
            BigDecimal minPassMarks = decimalOrNull(raw.get("minPassMarks"));
            Integer scale = intOrNull(raw.get("scale"));
            RoundingMode roundingMode = parseEnumOrDefault(
                    raw.get("roundingMode"), RoundingMode.class, RoundingMode.HALF_UP);

            List<ImprovementReplacement> replacements = new ArrayList<>();
            if (raw.get("improvementReplacements") instanceof Collection<?> repCol) {
                for (Object repObj : repCol) {
                    if (repObj instanceof Map<?, ?> repMap) {
                        String source = stringOrDefault(repMap.get("sourceType"), null);
                        String target = stringOrDefault(repMap.get("targetType"), null);
                        ReplacementMode mode = parseEnumOrDefault(
                                repMap.get("mode"), ReplacementMode.class, ReplacementMode.MAX_IF_HIGHER);
                        if (source != null && target != null) {
                            replacements.add(new ImprovementReplacement(source, target, mode));
                        }
                    }
                }
            }

            mappedComponents.add(new SchemeComponent(
                    code, label, kind, types, componentLabel,
                    maxMarks, minPassMarks, scale, roundingMode, replacements));
        }

        return new CieSchemeInput(
                s.id(),
                s.courseType(),
                s.schemeName(),
                s.maxTotalMarks(),
                s.minTotalMarks(),
                mappedComponents);
    }

    private static String stringOrDefault(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? fallback : text;
    }

    private static BigDecimal decimalOrDefault(Object value, BigDecimal fallback) {
        BigDecimal parsed = decimalOrNull(value);
        return parsed == null ? fallback : parsed;
    }

    private static BigDecimal decimalOrNull(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String str = value.toString().trim();
        return str.isEmpty() ? null : new BigDecimal(str);
    }

    private static Integer intOrNull(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        String str = value.toString().trim();
        return str.isEmpty() ? null : Integer.valueOf(str);
    }

    private static boolean booleanOrDefault(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(value.toString().trim());
    }

    private static <E extends Enum<E>> E parseEnumOrDefault(Object value, Class<E> type, E fallback) {
        if (value == null) {
            return fallback;
        }
        String str = value.toString().trim().toUpperCase(Locale.ROOT);
        if (str.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, str);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
