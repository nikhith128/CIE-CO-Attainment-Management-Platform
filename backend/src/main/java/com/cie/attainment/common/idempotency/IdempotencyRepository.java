package com.cie.attainment.common.idempotency;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Persistence contract for idempotency records.
 *
 * <p>{@link #tryStart} and {@link #restart} must be atomic so two concurrent requests with the same
 * key cannot both execute. The JDBC implementation relies on the unique index plus conditional
 * updates rather than read-then-write logic.</p>
 */
public interface IdempotencyRepository {

    /** Reserves the key when no unexpired record exists. */
    boolean tryStart(IdempotencyScope scope, String fingerprint, Duration ttl);

    /** Takes over a key whose record expired or failed, allowing a safe retry. */
    boolean restart(IdempotencyScope scope, String fingerprint, Duration ttl);

    Optional<StoredIdempotentResponse> find(IdempotencyScope scope);

    void complete(IdempotencyScope scope, int responseStatus, String responseBody);

    void fail(IdempotencyScope scope);

    /** Deletes expired idempotency rows at or before {@code before}. */
    int purgeExpired(Instant before);
}
