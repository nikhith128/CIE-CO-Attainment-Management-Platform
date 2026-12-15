package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.ChoiceGroupInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.SelectionRuleType;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationResult.ChoiceGroupTrace;
import com.cie.attainment.calculation.engine.CalculationResult.OptionBundleTrace;
import com.cie.attainment.calculation.engine.CalculationResult.StudentAssessmentTotal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Computes deterministic assessment totals ({@code CIE_TOTAL_BESTOF_V1}) per student and assessment,
 * supporting {@code BEST_OF}, {@code MANDATORY}, {@code ALL}, and {@code CUSTOM} choice groups.
 */
public final class CieTotalCalculator {

    public List<StudentAssessmentTotal> calculate(
            CalculationInput input, CalculationPolicy policy) {

        Map<UUID, Map<UUID, Map<UUID, StudentMarkInput>>> markIndex = indexMarks(input.marks());

        List<StudentInput> sortedStudents = input.students().stream()
                .sorted(Comparator.comparing(s -> s.studentId().toString()))
                .toList();
        List<AssessmentInput> sortedAssessments = input.assessments().stream()
                .filter(a -> a.assessmentCategory() == AssessmentCategoryType.FORMATIVE)
                .sorted(Comparator.comparing(a -> a.assessmentId().toString()))
                .toList();

        List<StudentAssessmentTotal> totals = new ArrayList<>();
        for (StudentInput student : sortedStudents) {
            Map<UUID, Map<UUID, StudentMarkInput>> studentMarksByAssessment =
                    markIndex.getOrDefault(student.studentId(), Map.of());
            for (AssessmentInput assessment : sortedAssessments) {
                Map<UUID, StudentMarkInput> marksForAssessment =
                        studentMarksByAssessment.getOrDefault(assessment.assessmentId(), Map.of());
                totals.add(calculateForStudentAssessment(
                        student.studentId(), assessment, marksForAssessment, policy));
            }
        }
        return totals;
    }

    private StudentAssessmentTotal calculateForStudentAssessment(
            UUID studentId,
            AssessmentInput assessment,
            Map<UUID, StudentMarkInput> marksByQuestion,
            CalculationPolicy policy) {

        List<QuestionInput> ungrouped = new ArrayList<>();
        Map<UUID, Map<String, List<QuestionInput>>> grouped = new HashMap<>();

        for (QuestionInput question : assessment.questions()) {
            if (question.choiceGroupId() == null) {
                ungrouped.add(question);
            } else {
                grouped.computeIfAbsent(question.choiceGroupId(), ignored -> new LinkedHashMap<>())
                        .computeIfAbsent(question.optionKey(), ignored -> new ArrayList<>())
                        .add(question);
            }
        }

        BigDecimal total = BigDecimal.ZERO;
        boolean hasAnyCountedMark = false;

        for (QuestionInput question : ungrouped) {
            BigDecimal contribution = effectiveMarkValue(
                    marksByQuestion.get(question.questionId()), policy);
            if (contribution != null) {
                total = total.add(contribution);
                hasAnyCountedMark = true;
            }
        }

        List<ChoiceGroupTrace> groupTraces = new ArrayList<>();
        List<ChoiceGroupInput> sortedGroups = assessment.choiceGroups().stream()
                .sorted(Comparator.comparingInt(ChoiceGroupInput::groupNo))
                .toList();

        for (ChoiceGroupInput group : sortedGroups) {
            Map<String, List<QuestionInput>> bundlesMap =
                    grouped.getOrDefault(group.choiceGroupId(), Map.of());
            ChoiceGroupTrace trace = evaluateChoiceGroup(group, bundlesMap, marksByQuestion, policy);
            groupTraces.add(trace);
            if (trace.groupContribution() != null) {
                total = total.add(trace.groupContribution());
                hasAnyCountedMark = true;
            }
        }

        BigDecimal finalTotal = hasAnyCountedMark
                ? total.setScale(policy.scale(), policy.roundingMode())
                : null;

        return new StudentAssessmentTotal(
                studentId,
                assessment.assessmentId(),
                assessment.assessmentName(),
                assessment.assessmentType(),
                finalTotal,
                assessment.maxMarks().setScale(policy.scale(), policy.roundingMode()),
                hasAnyCountedMark,
                groupTraces);
    }

    private ChoiceGroupTrace evaluateChoiceGroup(
            ChoiceGroupInput group,
            Map<String, List<QuestionInput>> bundlesMap,
            Map<UUID, StudentMarkInput> marksByQuestion,
            CalculationPolicy policy) {

        List<BundleSum> evaluated = new ArrayList<>();
        List<String> sortedOptionKeys = bundlesMap.keySet().stream().sorted().toList();

        for (String optionKey : sortedOptionKeys) {
            BigDecimal sum = BigDecimal.ZERO;
            boolean hasCounted = false;
            for (QuestionInput q : bundlesMap.get(optionKey)) {
                BigDecimal val = effectiveMarkValue(marksByQuestion.get(q.questionId()), policy);
                if (val != null) {
                    sum = sum.add(val);
                    hasCounted = true;
                }
            }
            evaluated.add(new BundleSum(
                    optionKey,
                    hasCounted ? sum.setScale(policy.scale(), policy.roundingMode()) : null,
                    hasCounted));
        }

        int limit = switch (group.selectionRule()) {
            case BEST_OF -> group.pickCount();
            case CUSTOM -> group.customTopN();
            case MANDATORY, ALL -> evaluated.size();
        };

        List<BundleSum> ranked = evaluated.stream()
                .sorted((a, b) -> {
                    if (a.sum() == null && b.sum() == null) {
                        return a.optionKey().compareTo(b.optionKey());
                    }
                    if (a.sum() == null) {
                        return 1;
                    }
                    if (b.sum() == null) {
                        return -1;
                    }
                    int cmp = b.sum().compareTo(a.sum());
                    return cmp != 0 ? cmp : a.optionKey().compareTo(b.optionKey());
                })
                .toList();

        List<String> winningKeys = new ArrayList<>();
        BigDecimal groupSum = BigDecimal.ZERO;
        boolean groupHasValue = false;

        int picked = 0;
        for (BundleSum bundle : ranked) {
            if (bundle.sum() != null && picked < limit) {
                winningKeys.add(bundle.optionKey());
                groupSum = groupSum.add(bundle.sum());
                groupHasValue = true;
                picked++;
            }
        }

        List<OptionBundleTrace> bundleTraces = evaluated.stream()
                .map(b -> new OptionBundleTrace(
                        b.optionKey(),
                        b.sum(),
                        b.hasCounted(),
                        winningKeys.contains(b.optionKey())))
                .toList();

        BigDecimal contribution = groupHasValue
                ? groupSum.setScale(policy.scale(), policy.roundingMode())
                : null;

        return new ChoiceGroupTrace(
                group.choiceGroupId(),
                group.groupName(),
                group.selectionRule().name(),
                group.selectionRule() == SelectionRuleType.BEST_OF ? group.pickCount() : group.customTopN(),
                bundleTraces,
                winningKeys,
                contribution);
    }

    static BigDecimal effectiveMarkValue(StudentMarkInput mark, CalculationPolicy policy) {
        if (mark == null) {
            return policy.missingMarkRule() == MarkInclusionRuleType.COUNT_AS_ZERO
                    ? BigDecimal.ZERO
                    : null;
        }
        return switch (mark.markStatus()) {
            case ENTERED -> mark.obtainedMarks();
            case NOT_ENTERED -> policy.missingMarkRule() == MarkInclusionRuleType.COUNT_AS_ZERO
                    ? BigDecimal.ZERO
                    : null;
            case ABSENT -> policy.absentMarkRule() == MarkInclusionRuleType.COUNT_AS_ZERO
                    ? BigDecimal.ZERO
                    : null;
            case WITHHELD -> policy.withheldMarkRule() == MarkInclusionRuleType.COUNT_AS_ZERO
                    ? BigDecimal.ZERO
                    : null;
            case EXEMPT -> policy.exemptMarkRule() == MarkInclusionRuleType.COUNT_AS_ZERO
                    ? BigDecimal.ZERO
                    : null;
        };
    }

    static Map<UUID, Map<UUID, Map<UUID, StudentMarkInput>>> indexMarks(
            List<StudentMarkInput> marks) {
        Map<UUID, Map<UUID, Map<UUID, StudentMarkInput>>> index = new HashMap<>();
        for (StudentMarkInput mark : marks) {
            index.computeIfAbsent(mark.studentId(), ignored -> new HashMap<>())
                    .computeIfAbsent(mark.assessmentId(), ignored -> new HashMap<>())
                    .put(mark.questionId(), mark);
        }
        return index;
    }

    private record BundleSum(String optionKey, BigDecimal sum, boolean hasCounted) {
    }
}
