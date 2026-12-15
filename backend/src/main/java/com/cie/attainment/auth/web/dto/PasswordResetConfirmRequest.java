package com.cie.attainment.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/auth/password-reset/confirm}. */
public record PasswordResetConfirmRequest(
        @NotBlank(message = "token is required.")
        @Size(max = 200, message = "token must be at most 200 characters.")
        String token,

        @NotBlank(message = "newPassword is required.")
        @Size(min = 12, max = 200, message = "newPassword must be between 12 and 200 characters.")
        String newPassword) {
}
