package com.cie.attainment.institution;

import java.time.Instant;
import java.util.UUID;

/** Read/domain model for {@code institutions}. */
public record Institution(
        UUID id,
        String name,
        String code,
        String address,
        Instant createdAt,
        Instant updatedAt) {
}
