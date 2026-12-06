package com.cie.attainment.course.web.dto;

import com.cie.attainment.course.CourseFacultyAssignment;
import java.time.Instant;
import java.util.UUID;

/** Faculty-assignment representation returned by {@code /api/courses/{courseId}/faculty}. */
public record CourseFacultyResponse(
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

    public static CourseFacultyResponse from(CourseFacultyAssignment assignment) {
        return new CourseFacultyResponse(
                assignment.id(),
                assignment.courseId(),
                assignment.facultyUserId(),
                assignment.facultyName(),
                assignment.facultyEmail(),
                assignment.academicYearId(),
                assignment.semesterId(),
                assignment.sectionId(),
                assignment.createdAt(),
                assignment.updatedAt());
    }
}
