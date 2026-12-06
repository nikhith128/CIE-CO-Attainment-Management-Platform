package com.cie.attainment.institution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An academic year row from {@code academic_years}.
 *
 * <p>{@code yearName} is the display label (for example {@code 2025-26}). The database does not
 * constrain its format, so the service only trims it; a stricter format is an open question, not an
 * assumption.</p>
 */
public record AcademicYear(
        UUID id,
        UUID institutionId,
        String yearName,
        LocalDate startDate,
        LocalDate endDate,
        AcademicYearStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
