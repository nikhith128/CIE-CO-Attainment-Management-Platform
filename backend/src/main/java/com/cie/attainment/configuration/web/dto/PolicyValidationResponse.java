package com.cie.attainment.configuration.web.dto;

import com.cie.attainment.common.error.ApiErrorDetail;
import com.cie.attainment.configuration.PolicyValidationResult;
import java.util.List;
import java.util.UUID;

/** Response of {@code POST /api/calculation-policies/{policyId}/validate}. */
public record PolicyValidationResponse(
        boolean valid,
        List<ApiErrorDetail> issues,
        List<UUID> overlappingApprovedPolicyIds) {

    public static PolicyValidationResponse from(PolicyValidationResult result) {
        return new PolicyValidationResponse(
                result.valid(), result.issues(), result.overlappingApprovedPolicyIds());
    }
}
