package com.cie.attainment.institution.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentService;
import com.cie.attainment.institution.web.dto.CreateDepartmentRequest;
import com.cie.attainment.institution.web.dto.DepartmentResponse;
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

/** Department list and create endpoints. */
@RestController
@RequestMapping(path = "/api/departments", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Academic setup", description = "Departments, academic years, semesters and sections")
public class DepartmentController {

    private static final Set<String> SORTABLE =
            Set.of("id", "name", "code", "createdAt", "updatedAt");

    private final DepartmentService departments;

    public DepartmentController(DepartmentService departments) {
        this.departments = departments;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('department:read')")
    @Operation(summary = "List departments of the caller's institution")
    public PageResponse<DepartmentResponse> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
        return PageResponse.from(departments.list(pageable).map(DepartmentResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('department:manage:institution')")
    @Operation(summary = "Create a department")
    public ApiResponse<DepartmentResponse> create(
            @Valid @RequestBody CreateDepartmentRequest request) {

        Department created = departments.create(request.name(), request.code());
        return ApiResponse.of(DepartmentResponse.from(created));
    }
}
