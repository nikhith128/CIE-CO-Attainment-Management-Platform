package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyCoLink;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyQuestionInput;
import com.cie.attainment.calculation.engine.CalculationPolicy.CesCoAggregationType;
import com.cie.attainment.calculation.engine.CalculationPolicy.CesQ6RuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationResult.CoSummaryAverages;
import com.cie.attainment.calculation.engine.CalculationResult.CourseCoAttainmentResult;
import com.cie.attainment.calculation.engine.CalculationResult.StudentCoResult;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Computes formative, summative, direct, optional indirect (CES), final CO attainment, and summary
 * averages per {@code docs/11-CALCULATION-LOGIC.md}.
 */
public final class AttainmentCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal LEVEL_1 = new BigDecimal("1");
    private static final BigDecimal LEVEL_2 = new BigDecimal("2");
    private static final BigDecimal LEVEL_3 = new BigDecimal("3");

    public AttainmentSummary calculate(
            CalculationInput input,
            CalculationPolicy policy,
            List<StudentCoResult> studentCoResults) {

        List<String> warnings = new ArrayList<>();

        SummativeOutcome summative = computeSummative(input, policy, warnings);
        Map<UUID, IndirectOutcome> indirectByCo = computeIndirect(input, policy, warnings);

        Map<UUID, List<StudentCoResult>> resultsByCo = new HashMap<>();
        for (StudentCoResult row : studentCoResults) {
            resultsByCo.computeIfAbsent(row.courseOutcomeId(), ignored -> new ArrayList<>()).add(row);
        }

        List<CourseOutcomeInput> sortedCos = input.courseOutcomes().stream()
                .sorted(Comparator.comparingInt(CourseOutcomeInput::coNumber)
                        .thenComparing(co -> co.id().toString()))
                .toList();

        List<CourseCoAttainmentResult> coAttainments = new ArrayList<>(sortedCos.size());
        for (CourseOutcomeInput co : sortedCos) {
            coAttainments.add(computeCoAttainment(
                    co,
                    resultsByCo.getOrDefault(co.id(), List.of()),
                    summative,
                    indirectByCo.get(co.id()),
                    policy,
                    warnings));
        }

        CoSummaryAverages averages = computeAverages(coAttainments, policy);
        return new AttainmentSummary(coAttainments, averages, warnings);
    }

    private CourseCoAttainmentResult computeCoAttainment(
            CourseOutcomeInput co,
            List<StudentCoResult> rows,
            SummativeOutcome summative,
            IndirectOutcome indirect,
            CalculationPolicy policy,
            List<String> warnings) {

        BigDecimal targetPercent = co.targetValueOverride() != null
                ? co.targetValueOverride()
                : policy.targetStudentScorePct();

        int eligible = 0;
        int meetingTarget = 0;
        for (StudentCoResult row : rows) {
            if (row.countedInDenominator() && row.percentage() != null) {
                eligible++;
                if (row.percentage().compareTo(targetPercent) >= 0) {
                    meetingTarget++;
                }
            }
        }

        BigDecimal formativePercent;
        if (eligible == 0) {
            formativePercent = ZERO.setScale(policy.scale(), policy.roundingMode());
            warnings.add("CO " + co.coCode() + " has zero eligible students for formative attainment.");
        } else {
            formativePercent = BigDecimal.valueOf(meetingTarget)
                    .multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(eligible), policy.scale(), policy.roundingMode());
        }
        BigDecimal formativeLevel = toLevel(formativePercent, policy);

        BigDecimal summativePercent = summative.percent();
        BigDecimal summativeLevel = summative.level();

        BigDecimal directValue = null;
        if (formativeLevel != null && summativeLevel != null) {
            directValue = policy.at2().multiply(summativeLevel)
                    .add(policy.at1().multiply(formativeLevel))
                    .divide(HUNDRED, policy.scale(), policy.roundingMode());
        }

        BigDecimal indirectPercent = indirect == null ? null : indirect.percent();
        BigDecimal indirectLevel = indirect == null ? null : indirect.level();

        BigDecimal finalValue = null;
        if (directValue != null && indirectLevel != null) {
            finalValue = policy.at3().multiply(directValue)
                    .add(policy.at4().multiply(indirectLevel))
                    .divide(HUNDRED, policy.scale(), policy.roundingMode());
        }

        BigDecimal gapPercent = targetPercent.subtract(formativePercent)
                .max(ZERO)
                .setScale(policy.scale(), policy.roundingMode());

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("policyVersionId", policy.policyVersionId().toString());
        trace.put("policyVersion", policy.versionLabel());
        trace.put("formulaIds", List.of(
                "FORMATIVE_PERCENT_V1",
                "LEVEL_THRESHOLD_V1",
                "SUMMATIVE_PERCENT_V1",
                "DIRECT_CO_V1",
                indirectLevel != null ? "INDIRECT_CO_V1" : "INDIRECT_PENDING_CES",
                finalValue != null ? "FINAL_CO_V1" : "FINAL_PENDING_INDIRECT"));
        trace.put("thresholds", Map.of(
                "targetStudentScorePct", targetPercent,
                "ax1", policy.ax1(),
                "ax2", policy.ax2(),
                "ax3", policy.ax3()));
        trace.put("weights", Map.of(
                "at1", policy.at1(),
                "at2", policy.at2(),
                "at3", policy.at3(),
                "at4", policy.at4()));
        trace.put("rounding", Map.of("mode", policy.roundingMode().name(), "scale", policy.scale()));
        trace.put("formative", Map.of(
                "eligibleStudents", eligible,
                "studentsMeetingTarget", meetingTarget,
                "percent", formativePercent,
                "level", formativeLevel));
        trace.put("summative", summative.trace());
        trace.put("directValue", directValue);
        trace.put("indirect", indirect == null ? Map.of("status", "PENDING_CES_OR_UNCONFIGURED") : indirect.trace());
        trace.put("finalValue", finalValue);
        trace.put("gapUnit", "PERCENT");
        trace.put("gapValue", gapPercent);

        return new CourseCoAttainmentResult(
                co.id(),
                co.coNumber(),
                co.coCode(),
                eligible,
                meetingTarget,
                formativePercent,
                formativeLevel,
                summativePercent,
                summativeLevel,
                directValue,
                indirectPercent,
                indirectLevel,
                finalValue,
                targetPercent.setScale(policy.scale(), policy.roundingMode()),
                gapPercent,
                trace);
    }

    private SummativeOutcome computeSummative(
            CalculationInput input, CalculationPolicy policy, List<String> warnings) {

        List<AssessmentInput> summativeAssessments = input.assessments().stream()
                .filter(a -> a.assessmentCategory() == AssessmentCategoryType.SUMMATIVE)
                .sorted(Comparator.comparing(a -> a.assessmentId().toString()))
                .toList();

        if (summativeAssessments.isEmpty()) {
            BigDecimal zeroPct = ZERO.setScale(policy.scale(), policy.roundingMode());
            warnings.add("No summative assessment configured; summative attainment defaulted to 0.");
            return new SummativeOutcome(
                    zeroPct,
                    ZERO,
                    Map.of("status", "NO_SUMMATIVE_ASSESSMENT", "eligibleCount", 0, "meetingTarget", 0));
        }

        AssessmentInput selected = selectSummativeAssessment(summativeAssessments, policy);
        BigDecimal summativeMax = policy.summativeSource().maxMarks();
        BigDecimal targetMarks = policy.targetStudentScorePct()
                .multiply(summativeMax)
                .divide(HUNDRED, 4, policy.roundingMode());

        Map<UUID, Map<UUID, Map<UUID, StudentMarkInput>>> markIndex =
                CieTotalCalculator.indexMarks(input.marks());

        int eligible = 0;
        int meetingTarget = 0;
        for (StudentInput student : input.students()) {
            Map<UUID, StudentMarkInput> stuAssessmentMarks = markIndex
                    .getOrDefault(student.studentId(), Map.of())
                    .getOrDefault(selected.assessmentId(), Map.of());

            for (QuestionInput question : selected.questions()) {
                StudentMarkInput mark = stuAssessmentMarks.get(question.questionId());
                MarkStatusType status = mark == null ? MarkStatusType.NOT_ENTERED : mark.markStatus();
                if (status == MarkStatusType.ENTERED) {
                    if (mark.obtainedMarks().compareTo(summativeMax) > 0) {
                        throw new CalculationException(
                                CalculationErrorCode.MARKS_EXCEEDS_MAX,
                                "Summative score exceeds configured summative maximum (" + summativeMax + ").");
                    }
                    eligible++;
                    if (mark.obtainedMarks().compareTo(targetMarks) >= 0) {
                        meetingTarget++;
                    }
                } else if (StudentCoCalculator.ruleFor(status, policy) == MarkInclusionRuleType.COUNT_AS_ZERO) {
                    eligible++;
                    if (ZERO.compareTo(targetMarks) >= 0) {
                        meetingTarget++;
                    }
                }
            }
        }

        BigDecimal summativePercent;
        if (eligible == 0) {
            summativePercent = ZERO.setScale(policy.scale(), policy.roundingMode());
            warnings.add("Summative assessment has zero eligible scores; summative attainment guarded to 0.");
        } else {
            summativePercent = BigDecimal.valueOf(meetingTarget)
                    .multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(eligible), policy.scale(), policy.roundingMode());
        }
        BigDecimal summativeLevel = toLevel(summativePercent, policy);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("sourceCode", policy.summativeSource().sourceCode());
        trace.put("assessmentId", selected.assessmentId().toString());
        trace.put("assessmentName", selected.assessmentName());
        trace.put("summativeMaxMarks", summativeMax);
        trace.put("summativeTargetMarks", targetMarks);
        trace.put("eligibleCount", eligible);
        trace.put("meetingTarget", meetingTarget);
        trace.put("percent", summativePercent);
        trace.put("level", summativeLevel);

        return new SummativeOutcome(summativePercent, summativeLevel, trace);
    }

    private AssessmentInput selectSummativeAssessment(
            List<AssessmentInput> summativeAssessments, CalculationPolicy policy) {
        String configuredType = policy.summativeSource() == null
                ? null
                : policy.summativeSource().assessmentType();
        if (configuredType != null && !configuredType.isBlank()) {
            for (AssessmentInput a : summativeAssessments) {
                if (configuredType.equalsIgnoreCase(a.assessmentType())) {
                    return a;
                }
            }
        }
        return summativeAssessments.get(0);
    }

    private Map<UUID, IndirectOutcome> computeIndirect(
            CalculationInput input, CalculationPolicy policy, List<String> warnings) {

        SurveyInput survey = input.survey();
        if (survey == null || !survey.closed()
                || policy.surveyPolicyConfig() == null
                || !policy.surveyPolicyConfig().indirectEnabled()) {
            return Map.of();
        }
        if (survey.respondentCount() <= 0) {
            warnings.add("Closed survey has zero respondents; indirect CO attainment omitted.");
            return Map.of();
        }
        BigDecimal minRate = policy.surveyPolicyConfig().minResponseRatePct();
        if (minRate != null && minRate.compareTo(ZERO) > 0 && !input.students().isEmpty()) {
            BigDecimal actualRate = BigDecimal.valueOf(survey.respondentCount())
                    .multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(input.students().size()),
                            policy.scale(), policy.roundingMode());
            if (actualRate.compareTo(minRate) < 0) {
                warnings.add("Survey response rate " + actualRate + "% is below minimum "
                        + minRate + "%; indirect CO attainment omitted.");
                return Map.of();
            }
        }

        Map<UUID, List<SurveyQuestionContribution>> byCo = new HashMap<>();
        for (SurveyQuestionInput q : survey.questions()) {
            if (!q.includeInAttainment() || q.mappedCos().isEmpty()) {
                continue;
            }
            List<Integer> allowedRatings = resolveAllowedRatings(q, policy.surveyPolicyConfig().q6Rule());
            int numerator = 0;
            for (Integer rating : allowedRatings) {
                numerator += q.ratingCounts().getOrDefault(rating, 0);
            }
            BigDecimal questionPct = BigDecimal.valueOf(numerator)
                    .multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(survey.respondentCount()),
                            policy.scale(),
                            policy.roundingMode());
            BigDecimal questionLevel = toLevel(questionPct, policy);

            for (SurveyCoLink link : q.mappedCos()) {
                byCo.computeIfAbsent(link.courseOutcomeId(), ignored -> new ArrayList<>())
                        .add(new SurveyQuestionContribution(
                                q.questionCode(),
                                questionPct,
                                questionLevel,
                                link.weight() == null ? BigDecimal.ONE : link.weight()));
            }
        }

        Map<UUID, IndirectOutcome> result = new HashMap<>();
        CesCoAggregationType agg = policy.surveyPolicyConfig().coAggregation();
        for (Map.Entry<UUID, List<SurveyQuestionContribution>> entry : byCo.entrySet()) {
            List<SurveyQuestionContribution> items = entry.getValue();
            BigDecimal aggregatedLevel = aggregateSurveyLevels(items, agg, policy);
            BigDecimal aggregatedPct = aggregateSurveyPercents(items, agg, policy);
            result.put(entry.getKey(), new IndirectOutcome(
                    aggregatedPct,
                    aggregatedLevel,
                    Map.of(
                            "surveyId", survey.surveyId() == null ? "" : survey.surveyId().toString(),
                            "aggregation", agg.name(),
                            "q6Rule", policy.surveyPolicyConfig().q6Rule().name(),
                            "respondentCount", survey.respondentCount(),
                            "percent", aggregatedPct,
                            "level", aggregatedLevel)));
        }
        return result;
    }

    private List<Integer> resolveAllowedRatings(SurveyQuestionInput q, CesQ6RuleType q6Rule) {
        if (!q.countedRatingValues().isEmpty()) {
            if ("Q6".equalsIgnoreCase(q.questionCode()) || q.sequenceNo() == 6) {
                return q6Rule == CesQ6RuleType.ALL_RATINGS
                        ? List.of(0, 1, 2, 3, 4)
                        : q.countedRatingValues();
            }
            return q.countedRatingValues();
        }
        if (("Q6".equalsIgnoreCase(q.questionCode()) || q.sequenceNo() == 6)
                && q6Rule == CesQ6RuleType.POSITIVE_ONLY) {
            return List.of(2, 3, 4);
        }
        return List.of(0, 1, 2, 3, 4);
    }

    private BigDecimal aggregateSurveyLevels(
            List<SurveyQuestionContribution> items,
            CesCoAggregationType agg,
            CalculationPolicy policy) {
        return switch (agg) {
            case MEAN -> {
                BigDecimal sum = items.stream()
                        .map(SurveyQuestionContribution::level)
                        .reduce(ZERO, BigDecimal::add);
                yield sum.divide(BigDecimal.valueOf(items.size()), policy.scale(), policy.roundingMode());
            }
            case WEIGHTED_MEAN -> {
                BigDecimal num = ZERO;
                BigDecimal den = ZERO;
                for (SurveyQuestionContribution item : items) {
                    num = num.add(item.level().multiply(item.weight()));
                    den = den.add(item.weight());
                }
                yield den.compareTo(ZERO) == 0
                        ? ZERO
                        : num.divide(den, policy.scale(), policy.roundingMode());
            }
            case MAX -> items.stream()
                    .map(SurveyQuestionContribution::level)
                    .max(Comparator.naturalOrder())
                    .orElse(ZERO);
            case UNSPECIFIED -> throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "CES CO aggregation rule is unspecified.");
        };
    }

    private BigDecimal aggregateSurveyPercents(
            List<SurveyQuestionContribution> items,
            CesCoAggregationType agg,
            CalculationPolicy policy) {
        return switch (agg) {
            case MEAN -> {
                BigDecimal sum = items.stream()
                        .map(SurveyQuestionContribution::percent)
                        .reduce(ZERO, BigDecimal::add);
                yield sum.divide(BigDecimal.valueOf(items.size()), policy.scale(), policy.roundingMode());
            }
            case WEIGHTED_MEAN -> {
                BigDecimal num = ZERO;
                BigDecimal den = ZERO;
                for (SurveyQuestionContribution item : items) {
                    num = num.add(item.percent().multiply(item.weight()));
                    den = den.add(item.weight());
                }
                yield den.compareTo(ZERO) == 0
                        ? ZERO
                        : num.divide(den, policy.scale(), policy.roundingMode());
            }
            case MAX -> items.stream()
                    .map(SurveyQuestionContribution::percent)
                    .max(Comparator.naturalOrder())
                    .orElse(ZERO);
            case UNSPECIFIED -> ZERO;
        };
    }

    public static BigDecimal toLevel(BigDecimal percent, CalculationPolicy policy) {
        if (percent == null) {
            return null;
        }
        if (percent.compareTo(policy.ax1()) < 0) {
            return ZERO;
        }
        if (percent.compareTo(policy.ax2()) < 0) {
            return LEVEL_1;
        }
        if (percent.compareTo(policy.ax3()) < 0) {
            return LEVEL_2;
        }
        return LEVEL_3;
    }

    private CoSummaryAverages computeAverages(
            List<CourseCoAttainmentResult> rows, CalculationPolicy policy) {

        return new CoSummaryAverages(
                averageOf(rows.stream().map(CourseCoAttainmentResult::formativePercent).toList(), policy),
                averageOf(rows.stream().map(CourseCoAttainmentResult::summativePercent).toList(), policy),
                averageOf(rows.stream().map(CourseCoAttainmentResult::directValue).toList(), policy),
                averageOf(rows.stream().map(CourseCoAttainmentResult::indirectLevel).toList(), policy),
                averageOf(rows.stream().map(CourseCoAttainmentResult::finalValue).toList(), policy),
                policy.coAverageBlankRule().name());
    }

    private BigDecimal averageOf(List<BigDecimal> values, CalculationPolicy policy) {
        if (values.isEmpty()) {
            return null;
        }
        List<BigDecimal> effective = policy.coAverageBlankRule() == CoAverageBlankRuleType.COUNT_AS_ZERO
                ? values.stream().map(v -> v == null ? ZERO : v).toList()
                : values.stream().filter(Objects::nonNull).toList();
        if (effective.isEmpty()) {
            return null;
        }
        BigDecimal sum = effective.stream().reduce(ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(effective.size()), policy.scale(), policy.roundingMode());
    }

    public record AttainmentSummary(
            List<CourseCoAttainmentResult> coAttainments,
            CoSummaryAverages averages,
            List<String> warnings) {
    }

    private record SummativeOutcome(
            BigDecimal percent,
            BigDecimal level,
            Map<String, Object> trace) {
    }

    private record IndirectOutcome(
            BigDecimal percent,
            BigDecimal level,
            Map<String, Object> trace) {
    }

    private record SurveyQuestionContribution(
            String questionCode,
            BigDecimal percent,
            BigDecimal level,
            BigDecimal weight) {
    }
}
