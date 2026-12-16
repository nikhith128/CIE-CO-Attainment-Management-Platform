package com.cie.attainment.configuration.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.configuration.CourseAssessmentSchemeService;
import com.cie.attainment.configuration.web.dto.CourseAssessmentSchemeResponse;
import com.cie.attainment.configuration.web.dto.CreateCourseAssessmentSchemeRequest;
import com.cie.attainment.configuration.web.dto.UpdateCourseAssessmentSchemeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * [PROVISIONAL] Manage configurable per-course-type CIE assessment schemes without code changes.
 */
@RestController
@RequestMapping(
        path = "/api/course-assessment-schemes",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Configuration", description = "Course CIE assessment scheme configuration")
public class CourseAssessmentSchemeController {

    private final CourseAssessmentSchemeService service;

    public CourseAssessmentSchemeController(CourseAssessmentSchemeService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "List visible course assessment schemes")
    public ApiResponse<List<CourseAssessmentSchemeResponse>> list(
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) String courseType) {
        return ApiResponse.of(service.list(courseId, courseType).stream()
                .map(CourseAssessmentSchemeResponse::from)
                .toList());
    }

    @GetMapping("/{schemeId}")
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "Get a course assessment scheme")
    public ApiResponse<CourseAssessmentSchemeResponse> get(@PathVariable UUID schemeId) {
        return ApiResponse.of(CourseAssessmentSchemeResponse.from(service.get(schemeId)));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Create an institution or course CIE assessment scheme")
    public ApiResponse<CourseAssessmentSchemeResponse> create(
            @Valid @RequestBody CreateCourseAssessmentSchemeRequest request) {
        boolean active = request.active() == null || request.active();
        return ApiResponse.of(CourseAssessmentSchemeResponse.from(service.create(
                request.courseId(),
                request.courseType(),
                request.schemeName(),
                request.maxTotalMarks(),
                request.minTotalMarks(),
                request.components(),
                active)));
    }

    @PutMapping(path = "/{schemeId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('config:manage:institution')")
    @Operation(summary = "Update an institution or course CIE assessment scheme")
    public ApiResponse<CourseAssessmentSchemeResponse> update(
            @PathVariable UUID schemeId,
            @Valid @RequestBody UpdateCourseAssessmentSchemeRequest request) {
        return ApiResponse.of(CourseAssessmentSchemeResponse.from(service.update(
                schemeId,
                request.courseType(),
                request.schemeName(),
                request.maxTotalMarks(),
                request.minTotalMarks(),
                request.components(),
                request.active())));
    }
}
