package com.cie.attainment.student.web.dto;

import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentStatus;
import java.time.Instant;
import java.util.UUID;

/** Student master response DTO. */
public record StudentResponse(
        UUID id,
        UUID institutionId,
        UUID departmentId,
        UUID userId,
        String usn,
        String fullName,
        String email,
        Integer admissionYear,
        UUID currentSemesterId,
        StudentStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static StudentResponse from(Student student) {
        return new StudentResponse(
                student.id(),
                student.institutionId(),
                student.departmentId(),
                student.userId(),
                student.usn(),
                student.fullName(),
                student.email(),
                student.admissionYear(),
                student.currentSemesterId(),
                student.status(),
                student.createdAt(),
                student.updatedAt());
    }
}
