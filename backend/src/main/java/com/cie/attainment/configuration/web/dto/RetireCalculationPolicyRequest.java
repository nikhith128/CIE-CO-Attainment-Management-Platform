package com.cie.attainment.configuration.web.dto;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Optional body of {@code POST /api/calculation-policies/{policyId}/retire}. */
public record RetireCalculationPolicyRequest(
        LocalDate effectiveTo,

        @Size(max = 2000, message = "must be at most 2000 characters")
        String notes) {
}
