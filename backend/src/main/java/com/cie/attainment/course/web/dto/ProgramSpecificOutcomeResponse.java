package com.cie.attainment.course.web.dto;

import com.cie.attainment.course.ProgramSpecificOutcome;
import java.time.Instant;
import java.util.UUID;

/** Programme Specific Outcome response DTO. */
public record ProgramSpecificOutcomeResponse(
        UUID id,
        UUID departmentId,
        String code,
        String title,
        String statement,
        Instant createdAt,
        Instant updatedAt) {

    public static ProgramSpecificOutcomeResponse from(ProgramSpecificOutcome pso) {
        return new ProgramSpecificOutcomeResponse(
                pso.id(),
                pso.departmentId(),
                pso.code(),
                pso.title(),
                pso.statement(),
                pso.createdAt(),
                pso.updatedAt());
    }
}
