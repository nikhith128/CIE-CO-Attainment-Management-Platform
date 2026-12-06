package com.cie.attainment.auth.token;

import java.time.Instant;
import java.util.UUID;

/**
 * Revocation list for individual access tokens.
 *
 * <p>Tokens are stateless, so logout records the token's {@code jti} until the token would have
 * expired anyway. Rows past {@code expires_at} may be purged (purge job is a hardening-step item).</p>
 */
public interface RevokedTokenRepository {

    boolean existsByJti(UUID jti);

    /**
     * Adds a revocation. Repeating the same {@code jti} is a no-op, so a client may call logout
     * twice without an error.
     */
    void revoke(UUID jti, UUID userId, Instant revokedAt, Instant expiresAt, String reason);

    /** Deletes revocation rows whose tokens have already expired at or before {@code before}. */
    int purgeExpired(Instant before);
}
