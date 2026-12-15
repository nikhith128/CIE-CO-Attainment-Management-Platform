package com.cie.attainment.auth.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Body of {@code PUT /api/users/{userId}/roles}. */
public record ReplaceUserRolesRequest(
        @NotNull(message = "roles is required.")
        @Valid
        List<RoleGrantRequest> roles) {
}
