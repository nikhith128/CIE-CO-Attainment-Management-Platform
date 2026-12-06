package com.cie.attainment.institution.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Body of {@code POST /api/sections}.
 *
 * <p>The semester must belong to the supplied academic year; the service rejects a mismatch.</p>
 */
public record CreateSectionRequest(
        @NotNull(message = "must not be null")
        UUID departmentId,

        @NotNull(message = "must not be null")
        UUID academicYearId,

        @NotNull(message = "must not be null")
        UUID semesterId,

        @NotBlank(message = "must not be blank")
        @Size(max = 40, message = "must be at most 40 characters")
        String sectionName) {
}
