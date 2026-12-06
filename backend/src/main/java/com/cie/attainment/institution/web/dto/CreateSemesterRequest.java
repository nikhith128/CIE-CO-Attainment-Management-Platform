package com.cie.attainment.institution.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Body of {@code POST /api/semesters}.
 *
 * <p>Dates are optional. When both are supplied the service requires {@code endDate} after
 * {@code startDate}.</p>
 */
public record CreateSemesterRequest(
        @NotNull(message = "must not be null")
        UUID academicYearId,

        @NotNull(message = "must not be null")
        @Min(value = 1, message = "must be between 1 and 12")
        @Max(value = 12, message = "must be between 1 and 12")
        Integer semesterNumber,

        LocalDate startDate,

        LocalDate endDate) {
}
