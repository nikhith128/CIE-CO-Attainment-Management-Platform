package com.cie.attainment.course.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.course.ProgramOutcome;
import com.cie.attainment.course.ProgramOutcomeService;
import com.cie.attainment.course.web.dto.CreateProgramOutcomeRequest;
import com.cie.attainment.course.web.dto.ProgramOutcomeResponse;
import com.cie.attainment.course.web.dto.UpdateProgramOutcomeRequest;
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

/** Programme outcome (PO) endpoints. */
@RestController
@RequestMapping(path = "/api/program-outcomes", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Outcomes", description = "Programme Outcomes (PO) and Programme Specific Outcomes (PSO)")
public class ProgramOutcomeController {

    private static final Set<String> SORTABLE =
            Set.of("id", "code", "title", "createdAt", "updatedAt");

    private final ProgramOutcomeService outcomes;

    public ProgramOutcomeController(ProgramOutcomeService outcomes) {
        this.outcomes = outcomes;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "List programme outcomes for the caller's institution")
    public PageResponse<ProgramOutcomeResponse> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("code"), Sort.Order.asc("id")));
        return PageResponse.from(outcomes.list(pageable).map(ProgramOutcomeResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create a programme outcome")
    public ApiResponse<ProgramOutcomeResponse> create(
            @Valid @RequestBody CreateProgramOutcomeRequest request) {
        ProgramOutcome created = outcomes.create(request.code(), request.title(), request.statement());
        return ApiResponse.of(ProgramOutcomeResponse.from(created));
    }

    @PatchMapping(path = "/{poId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Update a programme outcome title or statement")
    public ApiResponse<ProgramOutcomeResponse> update(
            @PathVariable UUID poId,
            @Valid @RequestBody UpdateProgramOutcomeRequest request) {
        ProgramOutcome updated = outcomes.update(poId, request.title(), request.statement());
        return ApiResponse.of(ProgramOutcomeResponse.from(updated));
    }
}
