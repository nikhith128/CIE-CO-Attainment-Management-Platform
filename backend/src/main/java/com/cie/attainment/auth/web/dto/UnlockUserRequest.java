package com.cie.attainment.auth.web.dto;

import jakarta.validation.constraints.Size;

/** Optional body of {@code POST /api/users/{userId}/unlock}. */
public record UnlockUserRequest(
        @Size(max = 500, message = "reason must be at most 500 characters.")
        String reason) {
}
