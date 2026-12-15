package com.cie.attainment.calculation.engine;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Deterministic output of a pure {@link CalculationEngine} run, including canonical SHA-256 input
 * hash and formula-level audit traces.
 */
public record CalculationResult(
        String inputHash,
        List<StudentAssessmentTotal> assessmentTotals,
        List<StudentAttendanceResult> attendanceResults,
        List<StudentCoResult> studentCoResults,
        List<CourseCoAttainmentResult> coAttainments,
        CoSummaryAverages averages,
        List<String> warnings,
        Map<String, Object> runTrace) {

    public record StudentAssessmentTotal(
            UUID studentId,
            UUID assessmentId,
            String assessmentName,
            String assessmentType,
            BigDecimal totalMarks,
            BigDecimal maxMarks,
            boolean hasEnteredMarks,
            List<ChoiceGroupTrace> groupTraces) {
    }

    public record ChoiceGroupTrace(
            UUID choiceGroupId,
            String groupName,
            String selectionRule,
            Integer pickCount,
            List<OptionBundleTrace> bundles,
            List<String> winningOptionKeys,
            BigDecimal groupContribution) {
    }

    public record OptionBundleTrace(
            String optionKey,
            BigDecimal sum,
            boolean hasEnteredMarks,
            boolean selected) {
    }

    public record StudentAttendanceResult(
            UUID studentId,
            UUID assessmentId,
            int attendedClasses,
            int conductedClasses,
            BigDecimal attendancePercent) {
    }

    public record StudentCoResult(
            UUID studentId,
            UUID courseOutcomeId,
            String coCode,
            BigDecimal earnedMarks,
            BigDecimal maxMarks,
            BigDecimal percentageExact,
            BigDecimal percentage,
            int mappedQuestionCount,
            boolean countedInDenominator,
            Map<String, Object> explanation) {
    }

    public record CourseCoAttainmentResult(
            UUID courseOutcomeId,
            int coNumber,
            String coCode,
            int studentsCounted,
            int studentsMeetingTarget,
            BigDecimal formativePercent,
            BigDecimal formativeLevel,
            BigDecimal summativePercent,
            BigDecimal summativeLevel,
            BigDecimal directValue,
            BigDecimal indirectPercent,
            BigDecimal indirectLevel,
            BigDecimal finalValue,
            BigDecimal targetPercent,
            BigDecimal gapValue,
            Map<String, Object> calculationTrace) {
    }

    public record CoSummaryAverages(
            BigDecimal formativePercentAverage,
            BigDecimal summativePercentAverage,
            BigDecimal directAverage,
            BigDecimal indirectAverage,
            BigDecimal finalAverage,
            String blankRuleApplied) {
    }
}
