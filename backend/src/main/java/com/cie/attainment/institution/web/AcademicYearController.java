package com.cie.attainment.institution.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearService;
import com.cie.attainment.institution.web.dto.AcademicYearResponse;
import com.cie.attainment.institution.web.dto.CreateAcademicYearRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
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

/** Academic-year list and create endpoints. */
@RestController
@RequestMapping(path = "/api/academic-years", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Academic setup", description = "Departments, academic years, semesters and sections")
public class AcademicYearController {

    private static final Set<String> SORTABLE =
            Set.of("id", "yearName", "startDate", "endDate", "status", "createdAt", "updatedAt");

    private final AcademicYearService academicYears;

    public AcademicYearController(AcademicYearService academicYears) {
        this.academicYears = academicYears;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('academic:read')")
    @Operation(summary = "List academic years")
    public PageResponse<AcademicYearResponse> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.desc("startDate"), Sort.Order.asc("id")));
        return PageResponse.from(academicYears.list(pageable).map(AcademicYearResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create an academic year")
    public ApiResponse<AcademicYearResponse> create(
            @Valid @RequestBody CreateAcademicYearRequest request) {

        AcademicYear created = academicYears.create(
                request.yearName(), request.startDate(), request.endDate(), request.status());
        return ApiResponse.of(AcademicYearResponse.from(created));
    }
}
