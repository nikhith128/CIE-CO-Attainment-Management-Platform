package com.cie.attainment.student;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Course roster entry joining {@code enrollments} with {@code students}. */
public record CourseEnrollment(
        UUID id,
        UUID studentId,
        String usn,
        String fullName,
        StudentStatus studentStatus,
        UUID departmentId,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID sectionId,
        LocalDate enrollmentDate,
        EnrollmentStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
