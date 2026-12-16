package com.cie.attainment.calculation.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * [PROVISIONAL] Declarative course CIE assessment scheme loaded from {@code course_assessment_schemes}.
 * Supports arbitrary course types (e.g., THEORY, INTEGRATED, LAB_ONLY) without code changes.
 */
public record CieSchemeInput(
        UUID schemeId,
        String courseType,
        String schemeName,
        BigDecimal maxTotalMarks,
        BigDecimal minTotalMarks,
        List<SchemeComponent> components) {

    public CieSchemeInput {
        components = components == null ? List.of() : List.copyOf(components);
    }

    public enum ComponentKind {
        AVERAGE,
        COMPONENT,
        SUM
    }

    public enum ReplacementMode {
        MAX_IF_HIGHER,
        ALWAYS_REPLACE
    }

    public record ImprovementReplacement(
            String sourceType,
            String targetType,
            ReplacementMode mode) {
    }

    public record SchemeComponent(
            String code,
            String label,
            ComponentKind kind,
            List<String> assessmentTypes,
            String componentLabel,
            BigDecimal maxMarks,
            BigDecimal minPassMarks,
            Integer scale,
            RoundingMode roundingMode,
            List<ImprovementReplacement> improvementReplacements) {

        public SchemeComponent {
            assessmentTypes = assessmentTypes == null ? List.of() : List.copyOf(assessmentTypes);
            improvementReplacements = improvementReplacements == null
                    ? List.of()
                    : List.copyOf(improvementReplacements);
        }
    }
}
