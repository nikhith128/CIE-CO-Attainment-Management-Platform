package com.cie.attainment.calculation.engine;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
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
        Map<String, Object> runTrace,
        List<StudentCieSchemeResult> cieSchemeResults,
        List<PoPsoCalculationResult> poPsoResults) {

    public CalculationResult(
            String inputHash,
            List<StudentAssessmentTotal> assessmentTotals,
            List<StudentAttendanceResult> attendanceResults,
            List<StudentCoResult> studentCoResults,
            List<CourseCoAttainmentResult> coAttainments,
            CoSummaryAverages averages,
            List<String> warnings,
            Map<String, Object> runTrace) {
        this(
                inputHash,
                assessmentTotals,
                attendanceResults,
                studentCoResults,
                coAttainments,
                averages,
                warnings,
                runTrace,
                List.of(),
                List.of());
    }

    public CalculationResult {
        assessmentTotals = assessmentTotals == null ? List.of() : List.copyOf(assessmentTotals);
        attendanceResults = attendanceResults == null ? List.of() : List.copyOf(attendanceResults);
        studentCoResults = studentCoResults == null ? List.of() : List.copyOf(studentCoResults);
        coAttainments = coAttainments == null ? List.of() : List.copyOf(coAttainments);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        runTrace = runTrace == null ? Map.of() : Map.copyOf(runTrace);
        cieSchemeResults = cieSchemeResults == null ? List.of() : List.copyOf(cieSchemeResults);
        poPsoResults = poPsoResults == null ? List.of() : List.copyOf(poPsoResults);
    }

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

    /**
     * [PROVISIONAL] Per-student course CIE scheme summary and eligibility status.
     */
    public record StudentCieSchemeResult(
            UUID studentId,
            UUID schemeId,
            String courseType,
            BigDecimal totalCieMarks,
            BigDecimal maxCieMarks,
            boolean meetsMinimums,
            Map<String, Object> componentBreakdown) {

        public StudentCieSchemeResult {
            componentBreakdown = componentBreakdown == null
                    ? Map.of()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(componentBreakdown));
        }
    }

    /**
     * [PROVISIONAL] Course PO/PSO attainment result computed separately per basis (DIRECT / INDIRECT).
     */
    public record PoPsoCalculationResult(
            CalculationInput.PoPsoTargetType targetType,
            UUID targetId,
            String targetCode,
            String basis,
            BigDecimal weightedSum,
            BigDecimal maxWeight,
            BigDecimal percentage,
            BigDecimal grade,
            int mappedCoCount,
            Map<String, Object> calculationTrace) {

        public PoPsoCalculationResult {
            calculationTrace = calculationTrace == null
                    ? Map.of()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(calculationTrace));
        }
    }
}
