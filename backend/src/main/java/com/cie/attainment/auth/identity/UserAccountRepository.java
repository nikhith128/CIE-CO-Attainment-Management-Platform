package com.cie.attainment.auth.identity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads and updates the authentication fields of {@code users}.
 *
 * <p>Email is stored lower-cased by a schema check constraint, so callers normalize before looking
 * up. Every lookup excludes soft-deleted rows.</p>
 */
public interface UserAccountRepository {

    Optional<UserAccount> findByEmail(String normalizedEmail);

    Optional<UserAccount> findById(UUID id);

    /** Records a successful sign-in. Does not touch the audit columns, which the trigger owns. */
    void touchLastLogin(UUID id, Instant at);
}
