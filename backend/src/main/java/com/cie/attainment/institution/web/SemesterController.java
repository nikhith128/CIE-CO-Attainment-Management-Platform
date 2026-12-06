package com.cie.attainment.institution.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterService;
import com.cie.attainment.institution.web.dto.CreateSemesterRequest;
import com.cie.attainment.institution.web.dto.SemesterResponse;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Semester list and create endpoints. */
@RestController
@RequestMapping(path = "/api/semesters", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Academic setup", description = "Departments, academic years, semesters and sections")
public class SemesterController {

    private static final Set<String> SORTABLE = Set.of(
            "id", "academicYearId", "semesterNumber", "startDate", "endDate",
            "createdAt", "updatedAt");

    private final SemesterService semesters;

    public SemesterController(SemesterService semesters) {
        this.semesters = semesters;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('academic:read')")
    @Operation(summary = "List semesters, optionally filtered by academic year")
    public PageResponse<SemesterResponse> list(
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(
                        Sort.Order.desc("academicYearId"),
                        Sort.Order.asc("semesterNumber"),
                        Sort.Order.asc("id")));
        return PageResponse.from(
                semesters.list(academicYearId, pageable).map(SemesterResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create a semester inside an academic year")
    public ApiResponse<SemesterResponse> create(@Valid @RequestBody CreateSemesterRequest request) {

        Semester created = semesters.create(
                request.academicYearId(),
                request.semesterNumber(),
                request.startDate(),
                request.endDate());
        return ApiResponse.of(SemesterResponse.from(created));
    }
}
