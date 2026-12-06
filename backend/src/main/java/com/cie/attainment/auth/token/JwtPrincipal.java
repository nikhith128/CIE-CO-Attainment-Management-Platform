package com.cie.attainment.auth.token;

import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.security.AuthenticatedActor;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The principal stored in the security context after a JWT is validated.
 *
 * <p>Implements {@link AuthenticatedActor} so the shared audit and idempotency utilities know who is
 * acting. Grants and permissions are loaded from the database on every request, so a revoked role or
 * a disabled account takes effect immediately. Permissions are also exposed as Spring authorities
 * for {@code @PreAuthorize} checks; the scope-sensitive decision is made by
 * {@link com.cie.attainment.auth.permission.AuthorizationService}.</p>
 */
public record JwtPrincipal(
        UUID userId,
        UUID institutionId,
        UUID tokenId,
        Instant expiresAt,
        List<UserRoleGrant> grants,
        Set<Permission> permissions) implements AuthenticatedActor {

    public JwtPrincipal {
        grants = grants == null ? List.of() : List.copyOf(grants);
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }

    /** Distinct role codes, for {@code /api/me} and for {@code ROLE_*} authorities. */
    public Set<String> roles() {
        return grants.stream()
                .map(UserRoleGrant::roleCode)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Permission codes, for the {@code hasAuthority(...)} form of {@code @PreAuthorize}. */
    public Set<String> permissionCodes() {
        return permissions.stream()
                .map(Permission::code)
                .collect(Collectors.toUnmodifiableSet());
    }
}
