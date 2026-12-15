package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.identity.UserStatus;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Body of {@code PATCH /api/users/{userId}}. */
public record UpdateUserRequest(
        @Size(max = 200, message = "fullName must be at most 200 characters.")
        String fullName,

        UUID departmentId,

        @Size(max = 30, message = "phone must be at most 30 characters.")
        String phone,

        UserStatus status) {
}
