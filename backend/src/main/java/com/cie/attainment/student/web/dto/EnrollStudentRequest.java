package com.cie.attainment.student.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** Body of {@code POST /api/courses/{courseId}/students}. */
public record EnrollStudentRequest(
        UUID studentId,

        @Size(max = 40, message = "usn must be at most 40 characters.")
        String usn,

        @NotNull(message = "academicYearId is required.")
        UUID academicYearId,

        @NotNull(message = "semesterId is required.")
        UUID semesterId,

        UUID sectionId,

        LocalDate enrollmentDate) {
}
