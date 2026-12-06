package com.cie.attainment.auth.identity;

import java.util.List;
import java.util.UUID;

/**
 * Reads the active role grants of a user.
 *
 * <p>Revocation is soft ({@code revoked_at} or {@code deleted_at}); an inactive grant never
 * contributes a role, so revoking a grant takes effect on the next request without waiting for a
 * token to expire.</p>
 */
public interface UserRoleGrantRepository {

    List<UserRoleGrant> findActiveGrants(UUID userId);
}
