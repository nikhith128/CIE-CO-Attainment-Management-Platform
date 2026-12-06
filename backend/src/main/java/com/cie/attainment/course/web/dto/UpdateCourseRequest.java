package com.cie.attainment.course.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of {@code PATCH /api/courses/{courseId}}.
 *
 * <p>Omitted ({@code null}) fields retain their current values. Passing an empty string for
 * {@code courseType} clears it to {@code null}.</p>
 */
public record UpdateCourseRequest(
        @Size(max = 200, message = "must be at most 200 characters")
        String title,

        @DecimalMin(value = "0.00", message = "must be zero or greater")
        @Digits(integer = 2, fraction = 2, message = "must have at most 2 integer and 2 fraction digits")
        BigDecimal credits,

        @Size(max = 40, message = "must be at most 40 characters")
        String courseType,

        @Min(value = 1, message = "must be between 1 and 20")
        @Max(value = 20, message = "must be between 1 and 20")
        Integer expectedCoCount) {
}
