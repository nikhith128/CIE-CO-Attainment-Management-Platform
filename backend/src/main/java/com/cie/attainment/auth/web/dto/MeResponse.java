package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.identity.AuthenticatedUser;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.auth.permission.RolePermissionCatalog;
import java.util.List;
import java.util.UUID;

/**
 * Current-user payload, following the example in {@code docs/10} §6.1.
 *
 * <p>{@code permissions} lists only the codes the caller's grants can actually carry at their
 * scope, so the UI can hide actions without guessing. The list is advisory: every endpoint still
 * re-checks the permission and the resource's scope on the server.</p>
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
                RolePermissionCatalog.effectivePermissions(authenticated.grants()).stream()
                        .map(Permission::code)
                        .sorted()
                        .toList());
    }
}
