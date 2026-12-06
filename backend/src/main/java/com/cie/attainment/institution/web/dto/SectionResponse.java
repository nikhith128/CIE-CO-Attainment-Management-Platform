package com.cie.attainment.institution.web.dto;

import com.cie.attainment.institution.Section;
import java.time.Instant;
import java.util.UUID;

/** Section representation returned by the setup endpoints. */
public record SectionResponse(
        UUID id,
        UUID departmentId,
        UUID academicYearId,
        UUID semesterId,
        String sectionName,
        Instant createdAt,
        Instant updatedAt) {

    public static SectionResponse from(Section section) {
        return new SectionResponse(
                section.id(),
                section.departmentId(),
                section.academicYearId(),
                section.semesterId(),
                section.name(),
                section.createdAt(),
                section.updatedAt());
    }
}
