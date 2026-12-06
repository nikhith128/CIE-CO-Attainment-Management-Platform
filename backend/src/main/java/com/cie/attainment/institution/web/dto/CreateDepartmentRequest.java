package com.cie.attainment.institution.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/departments}.
 *
 * <p>The institution is not accepted here: it comes from the authenticated caller.</p>
 */
public record CreateDepartmentRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 120, message = "must be at most 120 characters")
        String name,

        @NotBlank(message = "must not be blank")
        @Size(max = 40, message = "must be at most 40 characters")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$",
                message = "may contain only letters, digits, dot, underscore and hyphen")
        String code) {
}
