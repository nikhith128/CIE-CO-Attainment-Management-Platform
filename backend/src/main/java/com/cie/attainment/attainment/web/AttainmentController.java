package com.cie.attainment.attainment.web;

import com.cie.attainment.attainment.AttainmentService;
import com.cie.attainment.attainment.AttainmentService.CourseCieSummaryView;
import com.cie.attainment.attainment.AttainmentService.CoursePoAttainmentView;
import com.cie.attainment.attainment.AttainmentService.DepartmentAttainmentView;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * [PROVISIONAL] Course PO/PSO attainment, CIE scheme rollups, and department attainment endpoints.
 */
@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Attainment", description = "PO/PSO attainment, CIE rollups, and department summaries")
public class AttainmentController {

    private final AttainmentService service;

    public AttainmentController(AttainmentService service) {
        this.service = service;
    }

    @GetMapping("/api/courses/{courseId}/po-attainment")
    @PreAuthorize("hasAuthority('attainment:read:course')")
    @Operation(summary = "Get course PO and PSO attainment (direct and indirect separated)")
    public ApiResponse<CoursePoAttainmentView> getCoursePoAttainment(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID runId) {
        return ApiResponse.of(service.getCoursePoAttainment(courseId, runId));
    }

    @GetMapping("/api/courses/{courseId}/cie-summary")
    @PreAuthorize("hasAuthority('attainment:read:course')")
    @Operation(summary = "Get per-student CIE scheme summary and minimum eligibility")
    public ApiResponse<CourseCieSummaryView> getCourseCieSummary(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID runId) {
        return ApiResponse.of(service.getCourseCieSummary(courseId, runId));
    }

    @GetMapping("/api/departments/{departmentId}/attainment-summary")
    @PreAuthorize("hasAuthority('attainment:read:department')")
    @Operation(summary = "Get department-wide attainment summary across courses")
    public ApiResponse<DepartmentAttainmentView> getDepartmentAttainmentSummary(
            @PathVariable UUID departmentId) {
        return ApiResponse.of(service.getDepartmentSummary(departmentId));
    }
}
