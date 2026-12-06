package com.cie.attainment.auth.login;

import com.cie.attainment.auth.config.AuthProperties;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.audit.AuditContext;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decides whether a sign-in is currently locked out and records every attempt.
 *
 * <p>Lockout is derived from {@code login_attempts}, not written to {@code users.status}: the
 * threshold is a policy setting, and a derived lock expires on its own. The account is locked when
 * {@code max-failures} failed attempts fall inside {@code window} and the newest of them is less
 * than {@code duration} old. The same failure count from one IP throttles the login endpoint with
 * {@code 429 RATE_LIMITED} (docs/10 §6.1 rate table).</p>
 *
 * <p>Failure rows are written in their own transaction: the sign-in call throws, and a rollback must
 * not erase the evidence that eventually locks the account.</p>
 */
@Service
public class LoginAttemptService {

    private final LoginAttemptRepository repository;
    private final AuthProperties properties;

    public LoginAttemptService(LoginAttemptRepository repository, AuthProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /** Whether this account has reached the failure threshold and is still inside the lock duration. */
    public boolean accountIsLocked(UUID userId, Instant now) {
        AuthProperties.Lockout lockout = properties.lockout();
        LoginAttemptRepository.LoginFailureWindow window =
                repository.failuresForUser(userId, now.minus(lockout.window()));

        if (window.failures() < lockout.maxFailures() || window.lastFailureAt() == null) {
            return false;
        }
        return window.lastFailureAt().plus(lockout.duration()).isAfter(now);
    }

    /** Whether this IP has produced enough failures inside the window to be throttled. */
    public boolean ipIsThrottled(String ipAddress, Instant now) {
        if (ipAddress == null) {
            return false;
        }
        long failures = repository.failuresForIp(
                ipAddress, now.minus(properties.lockout().window()));
        return failures >= properties.lockout().maxFailures();
    }

    public void recordSuccess(UserAccount user, AuditContext context, Instant now) {
        repository.record(LoginAttempt.success(
                user.id(),
                user.institutionId(),
                user.email(),
                context.ipAddress(),
                context.userAgent(),
                now));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(
            UUID userId,
            UUID institutionId,
            String normalizedEmail,
            String failureReason,
            AuditContext context,
            Instant now) {
        repository.record(LoginAttempt.failure(
                userId,
                institutionId,
                normalizedEmail,
                failureReason,
                context.ipAddress(),
                context.userAgent(),
                now));
    }
}
