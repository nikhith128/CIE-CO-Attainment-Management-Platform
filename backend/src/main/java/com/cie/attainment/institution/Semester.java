package com.cie.attainment.institution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A semester row from {@code semesters}.
 *
 * <p>Semester numbers are scoped to their academic year by a unique index. Start and end dates are
 * optional; when both are present the database requires {@code end_date > start_date}.</p>
 */
public record Semester(
        UUID id,
        UUID academicYearId,
        int semesterNumber,
        LocalDate startDate,
        LocalDate endDate,
        Instant createdAt,
        Instant updatedAt) {
}
