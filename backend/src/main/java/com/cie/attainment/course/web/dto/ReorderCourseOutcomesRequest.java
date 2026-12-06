package com.cie.attainment.course.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Body of {@code PUT /api/courses/{courseId}/cos/reorder}. */
public record ReorderCourseOutcomesRequest(
        @NotEmpty(message = "must not be empty")
        List<@Valid Item> items) {

    public record Item(
            @NotNull(message = "must not be null")
            UUID id,

            @NotNull(message = "must not be null")
            @Min(value = 1, message = "must be between 1 and 20")
            @Max(value = 20, message = "must be between 1 and 20")
            Integer coNumber,

            @Size(max = 20, message = "must be at most 20 characters")
            @Pattern(regexp = "^[A-Za-z0-9._-]+$",
                    message = "may contain only letters, digits, dot, underscore and hyphen")
            String coCode) {
    }
}
