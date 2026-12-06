package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.identity.AuthenticatedUser;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserRoleGrant;
import java.util.List;
import java.util.UUID;

/**
 * Current-user payload, following the example in {@code docs/10} §6.1.
 *
 * <p>{@code permissions} is empty until the RBAC step resolves the permission matrix. Deny-by-default
 * is the safe value in the meantime; the field exists now so the response shape does not change
 * later.</p>
 */
public record MeResponse(
        UUID id,
        String fullName,
        String email,
        UUID institutionId,
        List<RoleGrantSummary> roles,
        List<String> permissions) {

    /** One role grant: the role code plus the scope it applies to. */
    public record RoleGrantSummary(String code, ScopeType scopeType, UUID scopeId) {
    }

    public static MeResponse from(AuthenticatedUser authenticated) {
        UserAccount user = authenticated.user();
        List<RoleGrantSummary> roles = authenticated.grants().stream()
                .map(grant -> new RoleGrantSummary(
                        grant.roleCode(), grant.scopeType(), grant.scopeId()))
                .toList();

        return new MeResponse(
                user.id(),
                user.fullName(),
                user.email(),
                user.institutionId(),
                roles,
                List.of());
    }
}
