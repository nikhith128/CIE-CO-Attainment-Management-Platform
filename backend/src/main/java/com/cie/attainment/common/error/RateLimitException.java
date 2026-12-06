package com.cie.attainment.common.error;

/**
 * Thrown when a caller exceeds a rate limit such as login throttling.
 *
 * <p>{@link GlobalExceptionHandler} translates {@link #retryAfterSeconds()} into the HTTP
 * {@code Retry-After} header on {@code 429 Too Many Requests} responses.</p>
 */
public class RateLimitException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitException(String message, long retryAfterSeconds) {
        super(ErrorCode.RATE_LIMITED, message);
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
