package com.cie.attainment.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/auth/change-password}. */
public record ChangePasswordRequest(
        @NotBlank(message = "currentPassword is required.")
        @Size(max = 200, message = "currentPassword must be at most 200 characters.")
        String currentPassword,

        @NotBlank(message = "newPassword is required.")
        @Size(min = 12, max = 200, message = "newPassword must be between 12 and 200 characters.")
        String newPassword) {
}
