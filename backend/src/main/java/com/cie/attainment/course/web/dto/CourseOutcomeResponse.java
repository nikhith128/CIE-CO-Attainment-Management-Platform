package com.cie.attainment.course.web.dto;

import com.cie.attainment.course.CourseOutcome;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Course-outcome representation returned by {@code /api/courses/{courseId}/cos}. */
public record CourseOutcomeResponse(
        UUID id,
        UUID courseId,
        int coNumber,
        String coCode,
        String statement,
        BigDecimal targetValue,
        Instant createdAt,
        Instant updatedAt) {

    public static CourseOutcomeResponse from(CourseOutcome outcome) {
        return new CourseOutcomeResponse(
                outcome.id(),
                outcome.courseId(),
                outcome.coNumber(),
                outcome.coCode(),
                outcome.statement(),
                outcome.targetValue(),
                outcome.createdAt(),
                outcome.updatedAt());
    }
}
