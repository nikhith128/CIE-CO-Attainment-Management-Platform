package com.cie.attainment.common.idempotency;

import java.util.Objects;
import java.util.UUID;

/**
 * Uniqueness scope of an idempotency key: same actor + method + path + key is one logical request,
 * as recorded in ADR-001.
 */
public record IdempotencyScope(
        UUID institutionId,
        UUID actorId,
        String method,
        String path,
        String key) {

    public IdempotencyScope {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(key, "key");
    }
}
