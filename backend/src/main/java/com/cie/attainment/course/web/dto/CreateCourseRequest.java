package com.cie.attainment.course.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Body of {@code POST /api/courses}.
 *
 * <p>Academic year, semester and section are deliberately absent: in the provisional schema they
 * belong to course delivery, not to the course-catalogue row (ADR-006).</p>
 */
public record CreateCourseRequest(
        @NotNull(message = "must not be null")
        UUID departmentId,

        @NotBlank(message = "must not be blank")
        @Size(max = 40, message = "must be at most 40 characters")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$",
                message = "may contain only letters, digits, dot, underscore and hyphen")
        String code,

        @NotBlank(message = "must not be blank")
        @Size(max = 200, message = "must be at most 200 characters")
        String title,

        @NotNull(message = "must not be null")
        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @Digits(integer = 2, fraction = 2, message = "must have at most 2 integer and 2 fraction digits")
        BigDecimal credits,

        @Size(max = 40, message = "must be at most 40 characters")
        String courseType,

        @Min(value = 1, message = "must be between 1 and 20")
        @Max(value = 20, message = "must be between 1 and 20")
        Integer expectedCoCount) {
}
