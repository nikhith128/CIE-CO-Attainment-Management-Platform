package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.PoPsoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.PoPsoTargetType;
import com.cie.attainment.calculation.engine.CalculationResult.CourseCoAttainmentResult;
import com.cie.attainment.calculation.engine.CalculationResult.PoPsoCalculationResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * [PROVISIONAL] Computes PO and PSO attainment separately for {@code DIRECT} and {@code INDIRECT}
 * sections without producing a combined grade. Only mapped COs with {@code strength > 0} and non-blank
 * attainment values are included in averages.
 */
final class PoPsoCalculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal THREE = new BigDecimal("3");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final String BASIS_DIRECT = "DIRECT";
    private static final String BASIS_INDIRECT = "INDIRECT";

    List<PoPsoCalculationResult> compute(
            CalculationInput input,
            List<CourseCoAttainmentResult> coAttainments,
            CalculationPolicy policy) {

        if (input.poPsoMappings().isEmpty() || coAttainments.isEmpty()) {
            return List.of();
        }

        Map<UUID, CourseCoAttainmentResult> coById = new LinkedHashMap<>();
        for (CourseCoAttainmentResult co : coAttainments) {
            coById.put(co.courseOutcomeId(), co);
        }

        Map<TargetKey, List<PoPsoMappingInput>> grouped = new LinkedHashMap<>();
        for (PoPsoMappingInput mapping : input.poPsoMappings()) {
            if (mapping.strength() <= 0 || mapping.targetId() == null) {
                continue;
            }
            TargetKey key = new TargetKey(mapping.targetType(), mapping.targetId(), mapping.targetCode());
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(mapping);
        }

        List<TargetKey> sortedTargets = grouped.keySet().stream()
                .sorted(Comparator.comparing((TargetKey k) -> k.targetType().name())
                        .thenComparing(k -> k.targetCode() == null ? "" : k.targetCode()))
                .toList();

        List<PoPsoCalculationResult> results = new ArrayList<>();
        for (TargetKey target : sortedTargets) {
            List<PoPsoMappingInput> targetMappings = grouped.get(target);
            PoPsoCalculationResult direct = computeBasis(
                    target, BASIS_DIRECT, targetMappings, coById, policy, true);
            if (direct != null) {
                results.add(direct);
            }
            PoPsoCalculationResult indirect = computeBasis(
                    target, BASIS_INDIRECT, targetMappings, coById, policy, false);
            if (indirect != null) {
                results.add(indirect);
            }
        }
        return results;
    }

    private PoPsoCalculationResult computeBasis(
            TargetKey target,
            String basis,
            List<PoPsoMappingInput> mappings,
            Map<UUID, CourseCoAttainmentResult> coById,
            CalculationPolicy policy,
            boolean directBasis) {

        BigDecimal weightedSum = ZERO;
        BigDecimal maxWeight = ZERO;
        int counted = 0;
        List<Map<String, Object>> coTraces = new ArrayList<>();

        for (PoPsoMappingInput mapping : mappings) {
            CourseCoAttainmentResult co = coById.get(mapping.courseOutcomeId());
            if (co == null) {
                continue;
            }
            BigDecimal coValue = directBasis ? co.directValue() : co.indirectLevel();
            if (coValue == null) {
                // [PROVISIONAL] Blank CO rows skipped in average; excluded from both sum and maxWeight.
                continue;
            }
            BigDecimal strength = BigDecimal.valueOf(mapping.strength());
            BigDecimal contribution = coValue.multiply(strength)
                    .divide(THREE, policy.scale(), policy.roundingMode());

            weightedSum = weightedSum.add(contribution);
            maxWeight = maxWeight.add(strength);
            counted++;

            Map<String, Object> itemTrace = new LinkedHashMap<>();
            itemTrace.put("courseOutcomeId", co.courseOutcomeId());
            itemTrace.put("coCode", co.coCode());
            itemTrace.put("coValue", coValue);
            itemTrace.put("strength", mapping.strength());
            itemTrace.put("contribution", contribution);
            coTraces.add(itemTrace);
        }

        if (counted == 0 || maxWeight.compareTo(ZERO) <= 0) {
            return null;
        }

        weightedSum = weightedSum.setScale(policy.scale(), policy.roundingMode());
        maxWeight = maxWeight.setScale(policy.scale(), policy.roundingMode());

        BigDecimal avgMappingWeight = maxWeight.divide(
                BigDecimal.valueOf(counted), policy.scale(), policy.roundingMode());
        BigDecimal percentage = weightedSum.multiply(HUNDRED)
                .divide(maxWeight, policy.scale(), policy.roundingMode());
        BigDecimal grade = percentage.multiply(avgMappingWeight)
                .divide(HUNDRED, policy.scale(), policy.roundingMode());

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("provisional", true);
        trace.put("basis", basis);
        trace.put("combinedGradeComputed", false);
        trace.put("mappingAverageRule", "STRENGTH_GT_ZERO_ONLY");
        trace.put("blankCoRule", "EXCLUDE_BLANK");
        trace.put("roundingMode", policy.roundingMode().name());
        trace.put("mappedCoCount", counted);
        trace.put("avgMappingWeight", avgMappingWeight);
        trace.put("weightedSum", weightedSum);
        trace.put("maxWeight", maxWeight);
        trace.put("percentage", percentage);
        trace.put("grade", grade);
        trace.put("coContributions", coTraces);

        return new PoPsoCalculationResult(
                target.targetType(),
                target.targetId(),
                target.targetCode(),
                basis,
                weightedSum,
                maxWeight,
                percentage,
                grade,
                counted,
                trace);
    }

    private record TargetKey(PoPsoTargetType targetType, UUID targetId, String targetCode) {
    }
}
