package com.cie.attainment.institution.web.dto;

import com.cie.attainment.institution.AcademicYearStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Body of {@code POST /api/academic-years}.
 *
 * <p>{@code status} is optional and defaults to the schema default, {@code UPCOMING}. The
 * institution is not accepted here: it comes from the authenticated caller.</p>
 */
public record CreateAcademicYearRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 40, message = "must be at most 40 characters")
        String yearName,

        @NotNull(message = "must not be null")
        LocalDate startDate,

        @NotNull(message = "must not be null")
        LocalDate endDate,

        AcademicYearStatus status) {
}
