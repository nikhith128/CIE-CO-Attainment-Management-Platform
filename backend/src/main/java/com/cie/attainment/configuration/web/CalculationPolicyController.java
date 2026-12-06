package com.cie.attainment.configuration.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.configuration.CalculationPolicyService;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.configuration.web.dto.CalculationPolicyResponse;
import com.cie.attainment.configuration.web.dto.CreateCalculationPolicyRequest;
import com.cie.attainment.configuration.web.dto.PolicyValidationResponse;
import com.cie.attainment.configuration.web.dto.RetireCalculationPolicyRequest;
import com.cie.attainment.configuration.web.dto.UpdateCalculationPolicyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Versioned calculation-policy configuration endpoints.
 *
 * <p>Manages configuration parameters, validation, approval and effective-date lifecycle only. No
 * attainment formula is evaluated here.</p>
 */
@RestController
@RequestMapping(
        path = "/api/calculation-policies",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Configuration", description = "Versioned calculation policy configuration")
public class CalculationPolicyController {

    private static final Set<String> SORTABLE = Set.of(
            "id", "versionNo", "versionName", "status", "effectiveFrom", "createdAt", "updatedAt");

    private final CalculationPolicyService policies;

    public CalculationPolicyController(CalculationPolicyService policies) {
        this.policies = policies;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "List calculation policy versions")
    public PageResponse<CalculationPolicyResponse> list(
            @RequestParam(required = false) PolicyStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.desc("versionNo"), Sort.Order.asc("id")));
        return PageResponse.from(
                policies.list(status, pageable).map(CalculationPolicyResponse::from));
    }

    @GetMapping("/{policyId}")
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "Get a calculation policy version")
    public ApiResponse<CalculationPolicyResponse> get(@PathVariable UUID policyId) {
        return ApiResponse.of(CalculationPolicyResponse.from(policies.get(policyId)));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create a new DRAFT calculation policy version")
    public ApiResponse<CalculationPolicyResponse> createDraft(
            @Valid @RequestBody CreateCalculationPolicyRequest request) {

        CalculationPolicyVersion created = policies.createDraft(request.toCommand());
        return ApiResponse.of(CalculationPolicyResponse.from(created));
    }

    @PatchMapping(path = "/{policyId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Update an existing DRAFT calculation policy version")
    public ApiResponse<CalculationPolicyResponse> updateDraft(
            @PathVariable UUID policyId,
            @Valid @RequestBody UpdateCalculationPolicyRequest request) {

        CalculationPolicyVersion updated = policies.updateDraft(policyId, request.toCommand());
        return ApiResponse.of(CalculationPolicyResponse.from(updated));
    }

    @PostMapping("/{policyId}/validate")
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Validate policy parameters and effective-date overlap without mutating")
    public ApiResponse<PolicyValidationResponse> validate(@PathVariable UUID policyId) {
        return ApiResponse.of(PolicyValidationResponse.from(policies.validate(policyId)));
    }

    @PostMapping({"/{policyId}/approve", "/{policyId}/activate"})
    @PreAuthorize("hasAuthority('config:approve:institution')")
    @Operation(summary = "Approve and activate a DRAFT policy version (freezes parameters)")
    public ApiResponse<CalculationPolicyResponse> approve(@PathVariable UUID policyId) {
        return ApiResponse.of(CalculationPolicyResponse.from(policies.approve(policyId)));
    }

    @PostMapping("/{policyId}/retire")
    @PreAuthorize("hasAuthority('config:approve:institution')")
    @Operation(summary = "Retire an APPROVED policy version, optionally closing effectiveTo")
    public ApiResponse<CalculationPolicyResponse> retire(
            @PathVariable UUID policyId,
            @Valid @RequestBody(required = false) RetireCalculationPolicyRequest request) {

        LocalDate effectiveTo = request == null ? null : request.effectiveTo();
        String notes = request == null ? null : request.notes();
        return ApiResponse.of(
                CalculationPolicyResponse.from(policies.retire(policyId, effectiveTo, notes)));
    }
}
