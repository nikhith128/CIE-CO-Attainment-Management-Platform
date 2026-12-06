package com.cie.attainment.common.idempotency;

import com.cie.attainment.common.error.ErrorCode;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Replay rules for {@code Idempotency-Key}.
 *
 * <ul>
 *   <li>New or expired key: execute.</li>
 *   <li>Completed key with the same fingerprint: replay the stored response.</li>
 *   <li>Completed key with a different fingerprint: {@code 409 IDEMPOTENCY_KEY_REUSED}.</li>
 *   <li>In-flight key: {@code 409 CONFLICT}; the client retries later.</li>
 *   <li>Failed key (for example a {@code 5xx}): retry is allowed.</li>
 * </ul>
 */
@Service
public class DefaultIdempotencyService implements IdempotencyService {

    private final IdempotencyRepository repository;
    private final IdempotencyProperties properties;

    public DefaultIdempotencyService(
            IdempotencyRepository repository, IdempotencyProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Override
    public IdempotencyDecision begin(IdempotencyScope scope, String fingerprint) {
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(fingerprint, "fingerprint");

        Duration ttl = properties.ttl();

        if (repository.tryStart(scope, fingerprint, ttl)) {
            return new IdempotencyDecision.Execute();
        }

        Optional<StoredIdempotentResponse> found = repository.find(scope);
        if (found.isEmpty()) {
            // The row disappeared between the insert and the select (concurrent purge): retry once.
            if (repository.tryStart(scope, fingerprint, ttl)) {
                return new IdempotencyDecision.Execute();
            }
            return new IdempotencyDecision.Conflict(
                    ErrorCode.CONFLICT,
                    "The idempotency record could not be reserved. Retry the request.");
        }

        StoredIdempotentResponse stored = found.get();

        if (stored.expired() || stored.status() == IdempotencyStatus.FAILED) {
            if (repository.restart(scope, fingerprint, ttl)) {
                return new IdempotencyDecision.Execute();
            }
            return inProgress();
        }

        if (!Objects.equals(stored.fingerprint(), fingerprint)) {
            return new IdempotencyDecision.Conflict(
                    ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "This Idempotency-Key was already used with a different request payload.");
        }

        if (stored.status() == IdempotencyStatus.COMPLETED) {
            int status = stored.responseStatus() == null ? 204 : stored.responseStatus();
            return new IdempotencyDecision.Replay(status, stored.responseBody());
        }

        return inProgress();
    }

    @Override
    public void complete(IdempotencyScope scope, int responseStatus, String responseBody) {
        if (responseStatus >= 500) {
            repository.fail(scope);
            return;
        }
        repository.complete(scope, responseStatus, responseBody);
    }

    @Override
    public void fail(IdempotencyScope scope) {
        repository.fail(scope);
    }

    private static IdempotencyDecision.Conflict inProgress() {
        return new IdempotencyDecision.Conflict(
                ErrorCode.CONFLICT,
                "A request with this Idempotency-Key is still in progress.");
    }
}
