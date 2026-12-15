package com.cie.attainment.auth.password;

import java.time.Instant;
import java.util.UUID;

/** Stored password-reset token metadata (never stores the raw token). */
public record PasswordResetToken(
        UUID id,
        UUID institutionId,
        UUID userId,
        String tokenHash,
        Instant expiresAt,
        Instant usedAt) {

    public boolean isUsableAt(Instant now) {
        return usedAt == null && expiresAt.isAfter(now);
    }
}
