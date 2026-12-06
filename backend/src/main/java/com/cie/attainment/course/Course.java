package com.cie.attainment.course;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A course-catalogue row from {@code courses}.
 *
 * <p>The schema keeps a course as a catalogue entry owned by a department. Academic year, semester
 * and section are not columns here; they belong to the delivery tables ({@code course_faculty},
 * {@code enrollments}, {@code assessments}). See ADR-006 for why the API follows the schema rather
 * than the illustrative request body in {@code docs/10}.</p>
 */
public record Course(
        UUID id,
        UUID departmentId,
        String code,
        String title,
        BigDecimal credits,
        String courseType,
        Integer expectedCoCount,
        Instant createdAt,
        Instant updatedAt) {
}
