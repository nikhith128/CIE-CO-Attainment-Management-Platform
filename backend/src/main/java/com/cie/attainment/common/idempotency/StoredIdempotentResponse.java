package com.cie.attainment.common.idempotency;

/**
 * A persisted idempotency record as read back for replay decisions.
 *
 * @param fingerprint   SHA-256 of the original request
 * @param status        current state
 * @param expired       whether {@code expires_at} has passed (computed by the database clock)
 * @param responseStatus stored HTTP status, present when completed
 * @param responseBody   stored JSON body, or {@code null}
 */
public record StoredIdempotentResponse(
        String fingerprint,
        IdempotencyStatus status,
        boolean expired,
        Integer responseStatus,
        String responseBody) {
}
