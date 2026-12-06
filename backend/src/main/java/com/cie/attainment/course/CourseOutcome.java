package com.cie.attainment.course;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A course-outcome row from {@code course_outcomes}.
 *
 * <p>Course outcomes are stored as rows rather than fixed columns, so any configured CO count
 * ({@code 1..20}) is supported without schema or formula assumptions (ADR-001 A09, OQ-03).</p>
 */
public record CourseOutcome(
        UUID id,
        UUID courseId,
        int coNumber,
        String coCode,
        String statement,
        BigDecimal targetValue,
        Instant createdAt,
        Instant updatedAt) {
}
