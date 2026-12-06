package com.cie.attainment.institution;

import java.time.Instant;
import java.util.UUID;

/**
 * A department row from {@code departments}.
 *
 * <p>{@code code} is stored upper-case and unique per institution (V2). The record is a read model,
 * not a JPA entity: the provisional schema is the source of truth (ADR-001).</p>
 */
public record Department(
        UUID id,
        UUID institutionId,
        String name,
        String code,
        Instant createdAt,
        Instant updatedAt) {
}
