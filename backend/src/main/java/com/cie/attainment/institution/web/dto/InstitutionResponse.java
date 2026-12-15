package com.cie.attainment.institution.web.dto;

import com.cie.attainment.institution.Institution;
import java.time.Instant;
import java.util.UUID;

/** Institution response DTO. */
public record InstitutionResponse(
        UUID id,
        String name,
        String code,
        String address,
        Instant createdAt,
        Instant updatedAt) {

    public static InstitutionResponse from(Institution institution) {
        return new InstitutionResponse(
                institution.id(),
                institution.name(),
                institution.code(),
                institution.address(),
                institution.createdAt(),
                institution.updatedAt());
    }
}
