package com.cie.attainment.institution.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionService;
import com.cie.attainment.institution.web.dto.CreateSectionRequest;
import com.cie.attainment.institution.web.dto.SectionResponse;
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

/** Section list and create endpoints. */
@RestController
@RequestMapping(path = "/api/sections", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Academic setup", description = "Departments, academic years, semesters and sections")
public class SectionController {

    private static final Set<String> SORTABLE =
            Set.of("id", "name", "createdAt", "updatedAt");

    private final SectionService sections;

    public SectionController(SectionService sections) {
        this.sections = sections;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('academic:read')")
    @Operation(summary = "List sections with optional department, year and semester filters")
    public PageResponse<SectionResponse> list(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
        return PageResponse.from(sections.list(departmentId, academicYearId, semesterId, pageable)
                .map(SectionResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create a section")
    public ApiResponse<SectionResponse> create(@Valid @RequestBody CreateSectionRequest request) {

        Section created = sections.create(
                request.departmentId(),
                request.academicYearId(),
                request.semesterId(),
                request.sectionName());
        return ApiResponse.of(SectionResponse.from(created));
    }
}
