package com.cie.attainment.auth.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrative read model of a row in {@code users}.
 *
 * <p>Never carries {@code password_hash}.</p>
 */
public record UserProfile(
        UUID id,
        UUID institutionId,
        UUID departmentId,
        String fullName,
        String email,
        String phone,
        UserStatus status,
        boolean mfaEnabled,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt) {
}
