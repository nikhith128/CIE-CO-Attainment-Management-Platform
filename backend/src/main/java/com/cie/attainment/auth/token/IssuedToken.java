package com.cie.attainment.auth.token;

import java.time.Instant;
import java.util.UUID;

/**
 * A freshly issued access token.
 *
 * @param value     the compact JWS, sent to the client as a Bearer token
 * @param tokenId   the {@code jti} claim, used for logout revocation
 * @param expiresAt the {@code exp} claim
 */
public record IssuedToken(String value, UUID tokenId, Instant expiresAt) {
}
