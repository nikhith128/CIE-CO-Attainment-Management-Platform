package com.cie.attainment.common.idempotency;

/** Decides whether a keyed request may run, and stores its outcome. */
public interface IdempotencyService {

    IdempotencyDecision begin(IdempotencyScope scope, String fingerprint);

    void complete(IdempotencyScope scope, int responseStatus, String responseBody);

    void fail(IdempotencyScope scope);
}
