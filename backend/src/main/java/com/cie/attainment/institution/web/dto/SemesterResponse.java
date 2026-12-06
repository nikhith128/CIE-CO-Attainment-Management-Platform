package com.cie.attainment.institution.web.dto;

import com.cie.attainment.institution.Semester;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Semester representation returned by the setup endpoints. */
public record SemesterResponse(
        UUID id,
        UUID academicYearId,
        int semesterNumber,
        LocalDate startDate,
        LocalDate endDate,
        Instant createdAt,
        Instant updatedAt) {

    public static SemesterResponse from(Semester semester) {
        return new SemesterResponse(
                semester.id(),
                semester.academicYearId(),
                semester.semesterNumber(),
                semester.startDate(),
                semester.endDate(),
                semester.createdAt(),
                semester.updatedAt());
    }
}
