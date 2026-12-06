package com.cie.attainment.common.idempotency;

import com.cie.attainment.common.error.ErrorCode;

/** What the idempotency layer tells the filter to do with the current request. */
public sealed interface IdempotencyDecision {

    /** No record exists (or it expired): execute the request and store the result. */
    record Execute() implements IdempotencyDecision {
    }

    /** A completed identical request exists: return the stored response without executing again. */
    record Replay(int status, String body) implements IdempotencyDecision {
    }

    /** The key cannot be used for this request. */
    record Conflict(ErrorCode code, String message) implements IdempotencyDecision {
    }
}
