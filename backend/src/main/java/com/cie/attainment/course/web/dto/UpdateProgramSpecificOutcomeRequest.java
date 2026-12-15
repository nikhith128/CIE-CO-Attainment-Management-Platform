package com.cie.attainment.course.web.dto;

import jakarta.validation.constraints.Size;

/** Body of {@code PATCH /api/program-specific-outcomes/{psoId}}. */
public record UpdateProgramSpecificOutcomeRequest(
        @Size(max = 200, message = "title must be at most 200 characters.")
        String title,

        @Size(max = 2000, message = "statement must be at most 2000 characters.")
        String statement) {
}
