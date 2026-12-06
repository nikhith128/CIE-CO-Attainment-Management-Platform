package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.LoginResult;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Successful sign-in payload, following the example in {@code docs/10} §6.1.
 *
 * @param user      the signed-in user with role codes and scopes
 * @param token     compact JWS for the {@code Authorization: Bearer} header
 * @param expiresAt token expiry, so the client can refresh its state before a 401
 */
public record LoginResponse(
        UserSummary user,
        String token,
        @JsonFormat(
                shape = JsonFormat.Shape.STRING,
                pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'",
                timezone = "UTC")
        Instant expiresAt) {

    /** The user block of a sign-in response. */
    public record UserSummary(
            UUID id,
            String fullName,
            String email,
            List<String> roles,
            List<ScopeDescription> scopes) {

        public UserSummary {
            roles = roles == null ? List.of() : List.copyOf(roles);
            scopes = scopes == null ? List.of() : List.copyOf(scopes);
        }
    }

    /** One grant scope as {@code {type, id}}; {@code id} is {@code null} for a global grant. */
    public record ScopeDescription(ScopeType type, UUID id) {
    }

    public static LoginResponse from(LoginResult result) {
        UserAccount user = result.user();
        List<String> roles = result.grants().stream()
                .map(UserRoleGrant::roleCode)
                .distinct()
                .sorted()
                .toList();
        List<ScopeDescription> scopes = result.grants().stream()
                .map(grant -> new ScopeDescription(grant.scopeType(), grant.scopeId()))
                .distinct()
                .toList();

        return new LoginResponse(
                new UserSummary(user.id(), user.fullName(), user.email(), roles, scopes),
                result.token().value(),
                result.token().expiresAt());
    }
}
