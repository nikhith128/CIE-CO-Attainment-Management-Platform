package com.cie.attainment.course.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of {@code POST /api/courses/{courseId}/cos}.
 *
 * <p>{@code coNumber} is optional; when omitted the service assigns the next available number.
 * {@code targetValue} is an optional course-level target percentage override ({@code 0..100}).</p>
 */
public record CreateCourseOutcomeRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 20, message = "must be at most 20 characters")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$",
                message = "may contain only letters, digits, dot, underscore and hyphen")
        String coCode,

        @Min(value = 1, message = "must be between 1 and 20")
        @Max(value = 20, message = "must be between 1 and 20")
        Integer coNumber,

        @NotBlank(message = "must not be blank")
        @Size(max = 2000, message = "must be at most 2000 characters")
        String statement,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @DecimalMax(value = "100.00", message = "must be 100.00 or less")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 integer and 2 fraction digits")
        BigDecimal targetValue) {
}
