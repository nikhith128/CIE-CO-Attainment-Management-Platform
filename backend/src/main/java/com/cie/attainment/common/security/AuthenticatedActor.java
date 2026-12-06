package com.cie.attainment.common.security;

import java.util.UUID;

/**
 * The authenticated caller as seen by shared utilities.
 *
 * <p>Implemented by the JWT principal in the authentication step. Until then the security context
 * has no principal of this type, so audit rows and idempotency records are written without an actor
 * and anonymous requests are never treated as idempotent.</p>
 */
public interface AuthenticatedActor {

    UUID userId();

    UUID institutionId();
}
