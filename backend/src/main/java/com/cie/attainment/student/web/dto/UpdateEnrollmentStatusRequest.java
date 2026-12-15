package com.cie.attainment.student.web.dto;

import com.cie.attainment.student.EnrollmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of {@code PATCH /api/courses/{courseId}/students/{enrollmentId}}. */
public record UpdateEnrollmentStatusRequest(
        @NotNull(message = "status is required.")
        EnrollmentStatus status,

        @Size(max = 500, message = "reason must be at most 500 characters.")
        String reason) {
}
