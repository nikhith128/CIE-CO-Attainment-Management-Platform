package com.cie.attainment.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Authentication policy that is not part of the JWT itself.
 *
 * @param mfaRequired when true, a correct password returns {@code AUTH_MFA_REQUIRED} instead of a
 *                    token. No second factor is implemented in phase 1; the flag is the hook
 *                    required by FR-AUTH-004 and OQ-04.
 * @param lockout     failed-login lockout settings (FR-AUTH-007)
 */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(boolean mfaRequired, Lockout lockout) {

    public AuthProperties {
        lockout = lockout == null ? new Lockout(null, null, null) : lockout;
    }

    /**
     * @param maxFailures consecutive failures that trigger a lockout
     * @param window      how far back failures are counted
     * @param duration    how long the account stays locked after the last counted failure
     */
    public record Lockout(Integer maxFailures, Duration window, Duration duration) {

        public Lockout {
            maxFailures = maxFailures == null ? 5 : maxFailures;
            window = window == null ? Duration.ofMinutes(15) : window;
            duration = duration == null ? Duration.ofMinutes(15) : duration;

            if (maxFailures < 1) {
                throw new IllegalArgumentException("app.auth.lockout.max-failures must be at least 1");
            }
            if (window.isZero() || window.isNegative()) {
                throw new IllegalArgumentException("app.auth.lockout.window must be positive");
            }
            if (duration.isZero() || duration.isNegative()) {
                throw new IllegalArgumentException("app.auth.lockout.duration must be positive");
            }
        }
    }
}
