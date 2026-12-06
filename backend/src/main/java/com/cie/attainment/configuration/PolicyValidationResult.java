package com.cie.attainment.configuration;

import com.cie.attainment.common.error.ApiErrorDetail;
import java.util.List;
import java.util.UUID;

/** Outcome of validating a {@link CalculationPolicyVersion} prior to or during approval. */
public record PolicyValidationResult(
        boolean valid,
        List<ApiErrorDetail> issues,
        List<UUID> overlappingApprovedPolicyIds) {
}
