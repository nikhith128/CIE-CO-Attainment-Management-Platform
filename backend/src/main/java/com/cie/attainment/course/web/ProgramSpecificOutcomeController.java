package com.cie.attainment.course.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.course.ProgramSpecificOutcome;
import com.cie.attainment.course.ProgramSpecificOutcomeService;
import com.cie.attainment.course.web.dto.CreateProgramSpecificOutcomeRequest;
import com.cie.attainment.course.web.dto.ProgramSpecificOutcomeResponse;
import com.cie.attainment.course.web.dto.UpdateProgramSpecificOutcomeRequest;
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

/** Programme specific outcome (PSO) endpoints. */
@RestController
@RequestMapping(path = "/api/program-specific-outcomes", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Outcomes", description = "Programme Outcomes (PO) and Programme Specific Outcomes (PSO)")
public class ProgramSpecificOutcomeController {

    private static final Set<String> SORTABLE =
            Set.of("id", "code", "title", "createdAt", "updatedAt");

    private final ProgramSpecificOutcomeService outcomes;

    public ProgramSpecificOutcomeController(ProgramSpecificOutcomeService outcomes) {
        this.outcomes = outcomes;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "List programme specific outcomes, optionally filtered by department")
    public PageResponse<ProgramSpecificOutcomeResponse> list(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("code"), Sort.Order.asc("id")));
        return PageResponse.from(
                outcomes.list(departmentId, pageable).map(ProgramSpecificOutcomeResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create a programme specific outcome for a department")
    public ApiResponse<ProgramSpecificOutcomeResponse> create(
            @Valid @RequestBody CreateProgramSpecificOutcomeRequest request) {
        ProgramSpecificOutcome created = outcomes.create(
                request.departmentId(), request.code(), request.title(), request.statement());
        return ApiResponse.of(ProgramSpecificOutcomeResponse.from(created));
    }

    @PatchMapping(path = "/{psoId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Update a programme specific outcome title or statement")
    public ApiResponse<ProgramSpecificOutcomeResponse> update(
            @PathVariable UUID psoId,
            @Valid @RequestBody UpdateProgramSpecificOutcomeRequest request) {
        ProgramSpecificOutcome updated = outcomes.update(psoId, request.title(), request.statement());
        return ApiResponse.of(ProgramSpecificOutcomeResponse.from(updated));
    }
}
