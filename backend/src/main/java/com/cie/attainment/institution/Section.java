package com.cie.attainment.institution;

import java.time.Instant;
import java.util.UUID;

/**
 * A section row from {@code sections}.
 *
 * <p>A section belongs to one department, one academic year and one semester of that year. The
 * combination is unique among non-deleted rows (V2).</p>
 */
public record Section(
        UUID id,
        UUID departmentId,
        UUID academicYearId,
        UUID semesterId,
        String name,
        Instant createdAt,
        Instant updatedAt) {
}
