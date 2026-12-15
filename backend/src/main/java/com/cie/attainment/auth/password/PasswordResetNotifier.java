package com.cie.attainment.auth.password;

import com.cie.attainment.auth.identity.UserAccount;
import java.time.Instant;

/**
 * Delivery hook for password-reset tokens.
 *
 * <p>Out-of-band email/notification integration belongs in a later notification channel. Separating
 * the delivery port keeps token generation testable without exposing raw reset tokens in HTTP
 * responses or logs.</p>
 */
public interface PasswordResetNotifier {

    void notifyResetRequested(UserAccount user, String rawToken, Instant expiresAt);
}
