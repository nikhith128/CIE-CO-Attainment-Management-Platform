package com.cie.attainment.institution.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.institution.Institution;
import com.cie.attainment.institution.InstitutionService;
import com.cie.attainment.institution.web.dto.CreateInstitutionRequest;
import com.cie.attainment.institution.web.dto.InstitutionResponse;
import com.cie.attainment.institution.web.dto.UpdateInstitutionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

/** Institution settings endpoints. */
@RestController
@RequestMapping(path = "/api/institutions", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Academic setup", description = "Institutions, departments, academic years, semesters and sections")
public class InstitutionController {

    private static final Set<String> SORTABLE =
            Set.of("id", "name", "code", "createdAt", "updatedAt");

    private final InstitutionService institutions;

    public InstitutionController(InstitutionService institutions) {
        this.institutions = institutions;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('institution:read')")
    @Operation(summary = "Get the caller's institution")
    public PageResponse<InstitutionResponse> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
        return PageResponse.from(institutions.list(pageable).map(InstitutionResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('institution:manage')")
    @Operation(summary = "Create an institution and seed defaults")
    public ApiResponse<InstitutionResponse> create(
            @Valid @RequestBody CreateInstitutionRequest request) {
        Institution created = institutions.create(request.name(), request.code(), request.address());
        return ApiResponse.of(InstitutionResponse.from(created));
    }

    @GetMapping("/{institutionId}")
    @PreAuthorize("hasAuthority('institution:read')")
    @Operation(summary = "Get institution details")
    public ApiResponse<InstitutionResponse> get(@PathVariable UUID institutionId) {
        return ApiResponse.of(InstitutionResponse.from(institutions.get(institutionId)));
    }

    @PatchMapping(path = "/{institutionId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('institution:manage')")
    @Operation(summary = "Update institution profile settings")
    public ApiResponse<InstitutionResponse> update(
            @PathVariable UUID institutionId,
            @Valid @RequestBody UpdateInstitutionRequest request) {
        Institution updated = institutions.update(institutionId, request.name(), request.address());
        return ApiResponse.of(InstitutionResponse.from(updated));
    }
}
