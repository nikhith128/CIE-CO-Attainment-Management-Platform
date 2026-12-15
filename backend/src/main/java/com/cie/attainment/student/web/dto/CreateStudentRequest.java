package com.cie.attainment.student.web.dto;

import com.cie.attainment.student.StudentStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Body of {@code POST /api/students}. */
public record CreateStudentRequest(
        @NotNull(message = "departmentId is required.")
        UUID departmentId,

        @NotBlank(message = "usn is required.")
        @Size(max = 40, message = "usn must be at most 40 characters.")
        String usn,

        @NotBlank(message = "fullName is required.")
        @Size(max = 200, message = "fullName must be at most 200 characters.")
        String fullName,

        @Email(message = "email must be a valid email address.")
        @Size(max = 254, message = "email must be at most 254 characters.")
        String email,

        @Min(value = 1950, message = "admissionYear must be 1950 or later.")
        @Max(value = 2100, message = "admissionYear must be 2100 or earlier.")
        Integer admissionYear,

        UUID currentSemesterId,

        StudentStatus status) {
}
