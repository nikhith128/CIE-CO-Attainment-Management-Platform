package com.cie.attainment.calculation.web;

import com.cie.attainment.calculation.CalculationResultService;
import com.cie.attainment.calculation.web.dto.CourseCoAttainmentResponse;
import com.cie.attainment.calculation.web.dto.CourseDashboardResponse;
import com.cie.attainment.calculation.web.dto.StudentCoResultResponse;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/courses/{courseId}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Calculations", description = "CO attainment and dashboard reads")
public class CourseAttainmentController {

    private final CalculationResultService results;

    public CourseAttainmentController(CalculationResultService results) {
        this.results = results;
    }

    @GetMapping("/co-attainment")
    @PreAuthorize("hasAuthority('calculation:read:course')")
    @Operation(summary = "List CO attainment for a course run (defaults to current run)")
    public ApiResponse<List<CourseCoAttainmentResponse>> coAttainment(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID runId) {
        return ApiResponse.of(results.listCoAttainment(courseId, runId).stream()
                .map(CourseCoAttainmentResponse::from)
                .toList());
    }

    @GetMapping("/co-attainment/{coId}/drilldown")
    @PreAuthorize("hasAuthority('calculation:read:course')")
    @Operation(summary = "Drill down to student CO results for a CO")
    public ApiResponse<List<StudentCoResultResponse>> drilldown(
            @PathVariable UUID courseId,
            @PathVariable UUID coId,
            @RequestParam(required = false) UUID runId) {
        return ApiResponse.of(results.drilldown(courseId, coId, runId).stream()
                .map(StudentCoResultResponse::from)
                .toList());
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('calculation:read:course')")
    @Operation(summary = "Course attainment dashboard (defaults to current run)")
    public ApiResponse<CourseDashboardResponse> dashboard(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID runId) {
        var snap = results.dashboard(courseId, runId);
        return ApiResponse.of(new CourseDashboardResponse(
                snap.courseId(),
                snap.calculationRunId(),
                snap.outcomes().stream().map(CourseCoAttainmentResponse::from).toList(),
                snap.averageDirectAttainment(),
                snap.averageFinalAttainment(),
                snap.cosBelowTarget()));
    }
}
