package com.cie.attainment.auth.web.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Credential sign-in body.
 *
 * <p>{@code username} is the field name used by {@code docs/10} §6.1 and carries the email address
 * (ADR-001 A01). {@code email} is accepted as an alias so a client that names the field after its
 * meaning still works; both are the same single identifier.</p>
 */
public record LoginRequest(
        @NotBlank(message = "Username is required.")
        @Size(max = 320, message = "Username must be at most 320 characters.")
        @JsonAlias("email")
        String username,

        @NotBlank(message = "Password is required.")
        @Size(max = 200, message = "Password must be at most 200 characters.")
        String password) {
}
