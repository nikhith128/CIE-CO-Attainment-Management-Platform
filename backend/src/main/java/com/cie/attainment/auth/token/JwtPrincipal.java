package com.cie.attainment.auth.token;

import com.cie.attainment.common.security.AuthenticatedActor;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * The principal stored in the security context after a JWT is validated.
 *
 * <p>Implements {@link AuthenticatedActor} so the shared audit and idempotency utilities know who is
 * acting. Roles are the caller's active role codes at request time.</p>
 */
public record JwtPrincipal(
        UUID userId,
        UUID institutionId,
        UUID tokenId,
        Instant expiresAt,
        Set<String> roles) implements AuthenticatedActor {

    public JwtPrincipal {
        roles = roles == null ? Set.of() : Set.copyOf(roles);
    }
}
