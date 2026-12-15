package com.cie.attainment.student.web.dto;

import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.StudentStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Course roster entry response DTO. */
public record CourseEnrollmentResponse(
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

    public static CourseEnrollmentResponse from(CourseEnrollment enrollment) {
        return new CourseEnrollmentResponse(
                enrollment.id(),
                enrollment.studentId(),
                enrollment.usn(),
                enrollment.fullName(),
                enrollment.studentStatus(),
                enrollment.departmentId(),
                enrollment.courseId(),
                enrollment.academicYearId(),
                enrollment.semesterId(),
                enrollment.sectionId(),
                enrollment.enrollmentDate(),
                enrollment.status(),
                enrollment.createdAt(),
                enrollment.updatedAt());
    }
}
