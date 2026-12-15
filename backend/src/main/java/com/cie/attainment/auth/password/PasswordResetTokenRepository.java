package com.cie.attainment.auth.password;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Persistence for {@code password_reset_tokens}. */
public interface PasswordResetTokenRepository {

    void insert(
            UUID id,
            UUID institutionId,
            UUID userId,
            String tokenHash,
            Instant expiresAt,
            String requestedIp,
            UUID actorId);

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    boolean markUsed(UUID id, Instant usedAt, UUID actorId);

    void invalidateActiveForUser(UUID userId, Instant now, UUID actorId);
}
