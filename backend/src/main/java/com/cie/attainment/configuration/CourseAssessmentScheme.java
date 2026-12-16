package com.cie.attainment.configuration;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * [PROVISIONAL] Declarative course CIE assessment scheme from {@code course_assessment_schemes}.
 * Stores component structure as JSON data so any course type (Theory, Integrated, Lab-only, etc.)
 * can be added or tuned without code changes.
 */
public record CourseAssessmentScheme(
        UUID id,
        UUID institutionId,
        UUID courseId,
        String courseType,
        String schemeName,
        BigDecimal maxTotalMarks,
        BigDecimal minTotalMarks,
        List<Map<String, Object>> components,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public CourseAssessmentScheme {
        components = components == null ? List.of() : List.copyOf(components);
    }
}
