package com.cie.attainment.student;

import java.time.Instant;
import java.util.UUID;

/** Read/domain model for {@code students}. */
public record Student(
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
}
