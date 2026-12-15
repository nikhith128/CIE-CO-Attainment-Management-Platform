package com.cie.attainment.course;

import java.time.Instant;
import java.util.UUID;

/** Read/domain model for {@code program_specific_outcomes}. */
public record ProgramSpecificOutcome(
        UUID id,
        UUID departmentId,
        String code,
        String title,
        String statement,
        Instant createdAt,
        Instant updatedAt) {
}
