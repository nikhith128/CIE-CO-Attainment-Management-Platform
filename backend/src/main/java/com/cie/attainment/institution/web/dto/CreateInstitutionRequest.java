package com.cie.attainment.institution.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/institutions}. */
public record CreateInstitutionRequest(
        @NotBlank(message = "name is required.")
        @Size(max = 200, message = "name must be at most 200 characters.")
        String name,

        @NotBlank(message = "code is required.")
        @Size(max = 40, message = "code must be at most 40 characters.")
        String code,

        @Size(max = 500, message = "address must be at most 500 characters.")
        String address) {
}
