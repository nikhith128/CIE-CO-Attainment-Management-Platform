package com.cie.attainment.institution.web.dto;

import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Academic-year representation returned by the setup endpoints. */
public record AcademicYearResponse(
        UUID id,
        UUID institutionId,
        String yearName,
        LocalDate startDate,
        LocalDate endDate,
        AcademicYearStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static AcademicYearResponse from(AcademicYear academicYear) {
        return new AcademicYearResponse(
                academicYear.id(),
                academicYear.institutionId(),
                academicYear.yearName(),
                academicYear.startDate(),
                academicYear.endDate(),
                academicYear.status(),
                academicYear.createdAt(),
                academicYear.updatedAt());
    }
}
