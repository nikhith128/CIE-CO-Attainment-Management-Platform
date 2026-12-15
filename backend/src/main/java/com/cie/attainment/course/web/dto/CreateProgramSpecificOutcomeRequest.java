package com.cie.attainment.course.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Body of {@code POST /api/program-specific-outcomes}. */
public record CreateProgramSpecificOutcomeRequest(
        @NotNull(message = "departmentId is required.")
        UUID departmentId,

        @NotBlank(message = "code is required.")
        @Size(max = 40, message = "code must be at most 40 characters.")
        String code,

        @Size(max = 200, message = "title must be at most 200 characters.")
        String title,

        @Size(max = 2000, message = "statement must be at most 2000 characters.")
        String statement) {
}
