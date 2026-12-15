package com.cie.attainment.calculation.web;

import com.cie.attainment.calculation.CalculationRunService;
import com.cie.attainment.calculation.web.dto.CalculationRunResponse;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/courses/{courseId}/calculations", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Calculations", description = "Calculation run history and status")
public class CalculationRunController {

    private static final Set<String> SORTABLE = Set.of("id", "createdAt", "completedAt", "status", "runType");

    private final CalculationRunService calculationRuns;

    public CalculationRunController(CalculationRunService calculationRuns) {
        this.calculationRuns = calculationRuns;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('calculation:read:course')")
    @Operation(summary = "List calculation runs for a course")
    public PageResponse<CalculationRunResponse> list(
            @PathVariable UUID courseId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return PageResponse.from(calculationRuns.list(courseId, pageable).map(CalculationRunResponse::from));
    }

    @GetMapping("/{runId}")
    @PreAuthorize("hasAuthority('calculation:read:course')")
    @Operation(summary = "Get a calculation run by id")
    public ApiResponse<CalculationRunResponse> get(
            @PathVariable UUID courseId,
            @PathVariable UUID runId) {
        return ApiResponse.of(CalculationRunResponse.from(calculationRuns.get(courseId, runId)));
    }
}
