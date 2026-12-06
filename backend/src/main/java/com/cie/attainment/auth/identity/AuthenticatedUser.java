package com.cie.attainment.auth.identity;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A loaded, currently valid user with their active role grants.
 *
 * @param user   the account row
 * @param grants every active grant; may be empty for a user without roles
 */
public record AuthenticatedUser(UserAccount user, List<UserRoleGrant> grants) {

    public AuthenticatedUser {
        grants = grants == null ? List.of() : List.copyOf(grants);
    }

    /** Distinct role codes, for the token principal and {@code /api/me}. */
    public Set<String> roleCodes() {
        return grants.stream()
                .map(UserRoleGrant::roleCode)
                .collect(Collectors.toUnmodifiableSet());
    }
}
