package com.cie.attainment.course;

import java.time.Instant;
import java.util.UUID;

/**
 * A faculty assignment row from {@code course_faculty}, enriched with the assigned user's display
 * fields for API responses.
 */
public record CourseFacultyAssignment(
        UUID id,
        UUID courseId,
        UUID facultyUserId,
        String facultyName,
        String facultyEmail,
        UUID academicYearId,
        UUID semesterId,
        UUID sectionId,
        Instant createdAt,
        Instant updatedAt) {
}
