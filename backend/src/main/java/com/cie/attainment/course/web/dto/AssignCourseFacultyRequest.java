package com.cie.attainment.course.web.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Body of {@code POST /api/courses/{courseId}/faculty}. */
public record AssignCourseFacultyRequest(
        @NotNull(message = "must not be null")
        UUID facultyUserId,

        @NotNull(message = "must not be null")
        UUID academicYearId,

        @NotNull(message = "must not be null")
        UUID semesterId,

        UUID sectionId) {
}
