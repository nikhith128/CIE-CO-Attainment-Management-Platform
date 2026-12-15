package com.cie.attainment.auth.password;

import com.cie.attainment.auth.identity.UserAccount;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default no-PII notifier used until an institutional email provider is wired.
 *
 * <p>Deliberately logs only the user id and expiry — never the email address or raw reset token.</p>
 */
@Component
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    @Override
    public void notifyResetRequested(UserAccount user, String rawToken, Instant expiresAt) {
        log.info("Password reset token issued for user {} expiring at {}", user.id(), expiresAt);
    }
}
