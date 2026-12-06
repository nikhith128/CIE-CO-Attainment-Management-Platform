package com.cie.attainment.common.idempotency;

/** Lifecycle state of an idempotency record; matches the V12 check constraint. */
public enum IdempotencyStatus {
    IN_PROGRESS,
    COMPLETED,
    FAILED
}
