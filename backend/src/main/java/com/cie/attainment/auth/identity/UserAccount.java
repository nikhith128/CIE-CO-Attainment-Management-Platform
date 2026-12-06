package com.cie.attainment.auth.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * The user columns authentication needs, read from the {@code users} table.
 *
 * <p>This is a read model, not a JPA entity: the SQL schema is the source of truth (see
 * {@code docs/decisions/ADR-004-authentication.md}), and only the columns listed here are selected.
 * {@code passwordHash} is {@code null} for SSO-only users (ADR-001 A05) and must never be logged or
 * copied into an audit payload.</p>
 *
 * @param status {@code ACTIVE}, {@code INACTIVE} or {@code LOCKED}; only {@code ACTIVE} may log in
 */
public record UserAccount(
        UUID id,
        UUID institutionId,
        UUID departmentId,
        String fullName,
        String email,
        String passwordHash,
        UserStatus status,
        boolean mfaEnabled,
        Instant lastLoginAt,
        Instant deletedAt) {

    /** True when this account may authenticate: not soft-deleted, not disabled, not locked. */
    public boolean isActive() {
        return deletedAt == null && status == UserStatus.ACTIVE;
    }
}
