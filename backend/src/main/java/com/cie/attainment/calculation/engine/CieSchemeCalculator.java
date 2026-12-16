package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationResult.StudentAssessmentTotal;
import com.cie.attainment.calculation.engine.CalculationResult.StudentCieSchemeResult;
import com.cie.attainment.calculation.engine.CieSchemeInput.ComponentKind;
import com.cie.attainment.calculation.engine.CieSchemeInput.ImprovementReplacement;
import com.cie.attainment.calculation.engine.CieSchemeInput.ReplacementMode;
import com.cie.attainment.calculation.engine.CieSchemeInput.SchemeComponent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * [PROVISIONAL] Computes per-student course CIE totals and minimum eligibility from a data-driven
 * {@link CieSchemeInput} without hardcoding any subject or course type.
 */
final class CieSchemeCalculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int INTERMEDIATE_SCALE = 6;

    List<StudentCieSchemeResult> compute(
            CalculationInput input,
            List<StudentAssessmentTotal> assessmentTotals) {

        CieSchemeInput scheme = input.cieScheme();
        if (scheme == null || scheme.components().isEmpty()) {
            return List.of();
        }

        Map<UUID, AssessmentInput> assessmentIndex = new LinkedHashMap<>();
        for (AssessmentInput assessment : input.assessments()) {
            assessmentIndex.put(assessment.assessmentId(), assessment);
        }

        Map<UUID, List<StudentAssessmentTotal>> totalsByStudent = new LinkedHashMap<>();
        for (StudentAssessmentTotal total : assessmentTotals) {
            totalsByStudent.computeIfAbsent(total.studentId(), k -> new ArrayList<>()).add(total);
        }

        List<StudentCieSchemeResult> results = new ArrayList<>();
        for (StudentInput student : input.students()) {
            List<StudentAssessmentTotal> studentTotals =
                    totalsByStudent.getOrDefault(student.studentId(), List.of());

            Map<String, Object> componentBreakdown = new LinkedHashMap<>();
            List<Map<String, Object>> componentTraces = new ArrayList<>();
            BigDecimal totalCie = ZERO;
            boolean meetsMinimums = true;

            for (SchemeComponent component : scheme.components()) {
                ComponentOutcome outcome =
                        evaluateComponent(component, studentTotals, assessmentIndex);
                totalCie = totalCie.add(outcome.score());
                if (!outcome.passed()) {
                    meetsMinimums = false;
                }
                componentTraces.add(outcome.trace());
            }

            totalCie = totalCie.setScale(2, RoundingMode.HALF_UP);
            if (scheme.minTotalMarks() != null && totalCie.compareTo(scheme.minTotalMarks()) < 0) {
                meetsMinimums = false;
            }

            componentBreakdown.put("provisional", true);
            componentBreakdown.put("schemeName", scheme.schemeName());
            componentBreakdown.put("courseType", scheme.courseType());
            componentBreakdown.put("totalCieMarks", totalCie);
            componentBreakdown.put("maxCieMarks", scheme.maxTotalMarks());
            componentBreakdown.put("minTotalMarks", scheme.minTotalMarks());
            componentBreakdown.put("meetsMinimums", meetsMinimums);
            componentBreakdown.put("components", componentTraces);

            results.add(new StudentCieSchemeResult(
                    student.studentId(),
                    scheme.schemeId(),
                    scheme.courseType(),
                    totalCie,
                    scheme.maxTotalMarks(),
                    meetsMinimums,
                    componentBreakdown));
        }
        return results;
    }

    private ComponentOutcome evaluateComponent(
            SchemeComponent component,
            List<StudentAssessmentTotal> studentTotals,
            Map<UUID, AssessmentInput> assessmentIndex) {

        BigDecimal targetSlotMax = component.maxMarks();
        Map<String, SlotScore> slotScores = new LinkedHashMap<>();
        for (String assessmentType : component.assessmentTypes()) {
            SlotScore rawSlot = resolveSlotScore(
                    assessmentType, component.componentLabel(), component.label(),
                    studentTotals, assessmentIndex, targetSlotMax);
            slotScores.put(normalize(assessmentType), rawSlot);
        }

        List<Map<String, Object>> replacementTraces = new ArrayList<>();
        for (ImprovementReplacement replacement : component.improvementReplacements()) {
            String targetKey = normalize(replacement.targetType());
            SlotScore currentTarget = slotScores.get(targetKey);
            if (currentTarget == null) {
                continue;
            }
            SlotScore sourceSlot = resolveSlotScore(
                    replacement.sourceType(), null, null,
                    studentTotals, assessmentIndex, targetSlotMax);
            boolean applied = false;
            if (sourceSlot.present()) {
                if (replacement.mode() == ReplacementMode.ALWAYS_REPLACE) {
                    applied = true;
                } else if (replacement.mode() == ReplacementMode.MAX_IF_HIGHER
                        && sourceSlot.scaledScore().compareTo(currentTarget.scaledScore()) > 0) {
                    applied = true;
                }
            }
            if (applied) {
                slotScores.put(targetKey, new SlotScore(
                        sourceSlot.rawObtained(),
                        sourceSlot.rawMax(),
                        sourceSlot.scaledScore(),
                        true,
                        true));
            }
            Map<String, Object> repTrace = new LinkedHashMap<>();
            repTrace.put("sourceType", replacement.sourceType());
            repTrace.put("targetType", replacement.targetType());
            repTrace.put("mode", replacement.mode().name());
            repTrace.put("sourceScore", sourceSlot.scaledScore());
            repTrace.put("originalTargetScore", currentTarget.scaledScore());
            repTrace.put("applied", applied);
            replacementTraces.add(repTrace);
        }

        BigDecimal rawComponentScore = aggregateSlots(component.kind(), List.copyOf(slotScores.values()));
        int scale = component.scale() != null ? component.scale() : 2;
        RoundingMode roundingMode = component.roundingMode() != null
                ? component.roundingMode()
                : RoundingMode.HALF_UP;
        BigDecimal finalScore = rawComponentScore.setScale(scale, roundingMode);

        boolean passed = component.minPassMarks() == null
                || finalScore.compareTo(component.minPassMarks()) >= 0;

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("code", component.code());
        trace.put("label", component.label());
        trace.put("kind", component.kind().name());
        trace.put("score", finalScore);
        trace.put("rawScore", rawComponentScore);
        trace.put("maxMarks", component.maxMarks());
        trace.put("minPassMarks", component.minPassMarks());
        trace.put("passed", passed);
        trace.put("scale", scale);
        trace.put("roundingMode", roundingMode.name());
        trace.put("slots", slotScores);
        trace.put("replacements", replacementTraces);

        return new ComponentOutcome(finalScore, passed, trace);
    }

    private BigDecimal aggregateSlots(ComponentKind kind, List<SlotScore> slots) {
        if (slots.isEmpty()) {
            return ZERO;
        }
        BigDecimal sum = slots.stream()
                .map(SlotScore::scaledScore)
                .reduce(ZERO, BigDecimal::add);
        return switch (kind) {
            case AVERAGE -> sum.divide(
                    BigDecimal.valueOf(slots.size()),
                    INTERMEDIATE_SCALE,
                    RoundingMode.HALF_UP);
            case COMPONENT, SUM -> sum;
        };
    }

    private SlotScore resolveSlotScore(
            String assessmentType,
            String requiredComponentLabel,
            String fallbackComponentTitle,
            List<StudentAssessmentTotal> studentTotals,
            Map<UUID, AssessmentInput> assessmentIndex,
            BigDecimal targetMaxMarks) {

        String normalizedType = normalize(assessmentType);
        List<StudentAssessmentTotal> matches = new ArrayList<>();
        for (StudentAssessmentTotal total : studentTotals) {
            if (!normalize(total.assessmentType()).equals(normalizedType)) {
                continue;
            }
            AssessmentInput def = assessmentIndex.get(total.assessmentId());
            String actualLabel = def != null ? def.componentLabel() : null;
            if (requiredComponentLabel == null || requiredComponentLabel.isBlank()) {
                matches.add(total);
            } else if (actualLabel != null && !actualLabel.isBlank()) {
                if (normalize(actualLabel).equals(normalize(requiredComponentLabel))) {
                    matches.add(total);
                }
            } else if (normalize(assessmentType).equals(normalize(requiredComponentLabel))
                    || normalize(total.assessmentName()).equals(normalize(requiredComponentLabel))
                    || (fallbackComponentTitle != null
                            && normalize(total.assessmentName()).equals(normalize(fallbackComponentTitle)))) {
                matches.add(total);
            }
        }

        if (matches.isEmpty()) {
            return new SlotScore(ZERO, ZERO, ZERO, false, false);
        }

        BigDecimal obtained = ZERO;
        BigDecimal rawMax = ZERO;
        boolean anyEntered = false;
        for (StudentAssessmentTotal match : matches) {
            obtained = obtained.add(match.totalMarks() != null ? match.totalMarks() : ZERO);
            rawMax = rawMax.add(match.maxMarks() != null ? match.maxMarks() : ZERO);
            if (match.hasEnteredMarks()) {
                anyEntered = true;
            }
        }

        BigDecimal scaled;
        if (rawMax.compareTo(ZERO) <= 0) {
            scaled = ZERO;
        } else if (targetMaxMarks != null
                && targetMaxMarks.compareTo(ZERO) > 0
                && rawMax.compareTo(targetMaxMarks) != 0) {
            scaled = obtained.multiply(targetMaxMarks)
                    .divide(rawMax, INTERMEDIATE_SCALE, RoundingMode.HALF_UP);
        } else {
            scaled = obtained;
        }

        return new SlotScore(obtained, rawMax, scaled, anyEntered, anyEntered);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private record SlotScore(
            BigDecimal rawObtained,
            BigDecimal rawMax,
            BigDecimal scaledScore,
            boolean hasEnteredMarks,
            boolean present) {
    }

    private record ComponentOutcome(
            BigDecimal score,
            boolean passed,
            Map<String, Object> trace) {
    }
}
