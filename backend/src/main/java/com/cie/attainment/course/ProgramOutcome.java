package com.cie.attainment.course;

import java.time.Instant;
import java.util.UUID;

/** Read/domain model for {@code program_outcomes}. */
public record ProgramOutcome(
        UUID id,
        UUID institutionId,
        String code,
        String title,
        String statement,
        Instant createdAt,
        Instant updatedAt) {
}
