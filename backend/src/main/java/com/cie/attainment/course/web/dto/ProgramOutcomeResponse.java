package com.cie.attainment.course.web.dto;

import com.cie.attainment.course.ProgramOutcome;
import java.time.Instant;
import java.util.UUID;

/** Programme Outcome response DTO. */
public record ProgramOutcomeResponse(
        UUID id,
        UUID institutionId,
        String code,
        String title,
        String statement,
        Instant createdAt,
        Instant updatedAt) {

    public static ProgramOutcomeResponse from(ProgramOutcome po) {
        return new ProgramOutcomeResponse(
                po.id(),
                po.institutionId(),
                po.code(),
                po.title(),
                po.statement(),
                po.createdAt(),
                po.updatedAt());
    }
}
