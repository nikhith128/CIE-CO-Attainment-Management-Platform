package com.cie.attainment.calculation.web;

import com.cie.attainment.calculation.CalculationPolicyPreviewService;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/calculation-policies/{policyId}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Calculations", description = "Policy impact preview")
public class PolicyImpactPreviewController {

    private final CalculationPolicyPreviewService previewService;

    public PolicyImpactPreviewController(CalculationPolicyPreviewService previewService) {
        this.previewService = previewService;
    }

    @PostMapping("/impact-preview")
    @PreAuthorize("hasAuthority('calculation:run:course')")
    @Operation(summary = "Preview impact of a policy against a course without persisting")
    public ApiResponse<Map<String, Object>> preview(
            @PathVariable UUID policyId,
            @RequestParam UUID courseId) {
        return ApiResponse.of(previewService.preview(policyId, courseId));
    }
}
