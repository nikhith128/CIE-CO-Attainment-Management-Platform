package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.identity.UserStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Body of {@code POST /api/users}. */
public record CreateUserRequest(
        @NotBlank(message = "fullName is required.")
        @Size(max = 200, message = "fullName must be at most 200 characters.")
        String fullName,

        @NotBlank(message = "email is required.")
        @Email(message = "email must be a valid email address.")
        @Size(max = 254, message = "email must be at most 254 characters.")
        String email,

        UUID departmentId,

        @Size(max = 30, message = "phone must be at most 30 characters.")
        String phone,

        UserStatus status,

        @Size(min = 12, max = 200, message = "password must be between 12 and 200 characters.")
        String password,

        @Valid
        List<RoleGrantRequest> roles) {
}
