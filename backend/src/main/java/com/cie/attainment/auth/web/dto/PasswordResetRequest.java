package com.cie.attainment.auth.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/auth/password-reset/request}. */
public record PasswordResetRequest(
        @NotBlank(message = "email is required.")
        @Email(message = "email must be a valid email address.")
        @Size(max = 254, message = "email must be at most 254 characters.")
        String email) {
}
