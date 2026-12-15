package com.cie.attainment.auth.web.dto;

import jakarta.validation.constraints.Size;

/** Body of {@code PATCH /api/me} (FR-AUTH-005). */
public record UpdateProfileRequest(
        @Size(max = 200, message = "fullName must be at most 200 characters.")
        String fullName,

        @Size(max = 30, message = "phone must be at most 30 characters.")
        String phone) {
}
