package com.cie.attainment.auth.login;

import java.time.Instant;
import java.util.UUID;

/**
 * One sign-in attempt, successful or not, for the lockout window.
 *
 * @param userId        {@code null} when the email is unknown
 * @param institutionId {@code null} when the email is unknown
 * @param email         the attempted identifier, already normalized to lower case
 * @param failureReason machine-readable reason for a failed attempt; {@code null} on success
 */
public record LoginAttempt(
        UUID userId,
        UUID institutionId,
        String email,
        boolean successful,
        String failureReason,
        String ipAddress,
        String userAgent,
        Instant attemptedAt) {

    public static LoginAttempt success(
            UUID userId,
            UUID institutionId,
            String email,
            String ipAddress,
            String userAgent,
            Instant attemptedAt) {
        return new LoginAttempt(
                userId, institutionId, email, true, null, ipAddress, userAgent, attemptedAt);
    }

    public static LoginAttempt failure(
            UUID userId,
            UUID institutionId,
            String email,
            String failureReason,
            String ipAddress,
            String userAgent,
            Instant attemptedAt) {
        return new LoginAttempt(
                userId, institutionId, email, false, failureReason, ipAddress, userAgent, attemptedAt);
    }
}
