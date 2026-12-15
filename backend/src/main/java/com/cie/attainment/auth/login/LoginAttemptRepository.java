package com.cie.attainment.auth.login;

import java.time.Instant;
import java.util.UUID;

/** Reads and writes the {@code login_attempts} history used for lockout decisions. */
public interface LoginAttemptRepository {

    void record(LoginAttempt attempt);

    /** Failed attempts for one account since {@code since}, plus the most recent one. */
    LoginFailureWindow failuresForUser(UUID userId, Instant since);

    /** Failed attempts from one IP literal since {@code since}. */
    long failuresForIp(String ipAddress, Instant since);

    /** Deletes failed login attempt rows for {@code userId} when an admin unlocks the account. */
    void clearFailuresForUser(UUID userId);

    /** Deletes login attempt rows recorded strictly before {@code before}. */
    int purgeOlderThan(Instant before);

    /**
     * @param failures      count of failed attempts inside the window
     * @param lastFailureAt newest failure, or {@code null} when the count is zero
     */
    record LoginFailureWindow(long failures, Instant lastFailureAt) {
    }
}
