package com.cie.attainment.institution.web.dto;

import jakarta.validation.constraints.Size;

/** Body of {@code PATCH /api/institutions/{institutionId}}. */
public record UpdateInstitutionRequest(
        @Size(max = 200, message = "name must be at most 200 characters.")
        String name,

        @Size(max = 500, message = "address must be at most 500 characters.")
        String address) {
}
