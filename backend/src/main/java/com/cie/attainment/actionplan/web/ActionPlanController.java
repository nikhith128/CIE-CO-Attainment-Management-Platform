package com.cie.attainment.actionplan.web;

import com.cie.attainment.actionplan.ActionPlanService;
import com.cie.attainment.actionplan.ActionPlanService.AddActionCommand;
import com.cie.attainment.actionplan.ActionPlanService.CreatePlanCommand;
import com.cie.attainment.actionplan.ActionPlanService.UpdateActionCommand;
import com.cie.attainment.actionplan.ActionPlanService.UpdatePlanCommand;
import com.cie.attainment.actionplan.ActionPlanStatus;
import com.cie.attainment.actionplan.web.dto.ActionPlanActionResponse;
import com.cie.attainment.actionplan.web.dto.ActionPlanResponse;
import com.cie.attainment.actionplan.web.dto.AddActionItemRequest;
import com.cie.attainment.actionplan.web.dto.CreateActionPlanRequest;
import com.cie.attainment.actionplan.web.dto.ReviewActionPlanRequest;
import com.cie.attainment.actionplan.web.dto.UpdateActionItemRequest;
import com.cie.attainment.actionplan.web.dto.UpdateActionPlanRequest;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Action Plans", description = "Course action plans, corrective actions, and HOD review workflow")
public class ActionPlanController {

    private static final Set<String> SORTABLE = Set.of("id", "title", "status", "createdAt", "updatedAt");

    private final ActionPlanService service;

    public ActionPlanController(ActionPlanService service) {
        this.service = service;
    }

    @GetMapping("/api/courses/{courseId}/action-plans")
    @PreAuthorize("hasAnyAuthority('actionplan:read:course','actionplan:read:department')")
    @Operation(summary = "List action plans for a course")
    public PageResponse<ActionPlanResponse> listByCourse(
            @PathVariable UUID courseId,
            @RequestParam(required = false) ActionPlanStatus status,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return PageResponse.from(
                service.listByCourse(courseId, status, academicYearId, pageable).map(ActionPlanResponse::from));
    }

    @GetMapping("/api/departments/{departmentId}/action-plans")
    @PreAuthorize("hasAuthority('actionplan:read:department')")
    @Operation(summary = "List department action plans (HOD review queue)")
    public PageResponse<ActionPlanResponse> listByDepartment(
            @PathVariable UUID departmentId,
            @RequestParam(required = false) ActionPlanStatus status,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return PageResponse.from(
                service.listByDepartment(departmentId, status, academicYearId, pageable).map(ActionPlanResponse::from));
    }

    @PostMapping(path = "/api/courses/{courseId}/action-plans", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('actionplan:write:course')")
    @Operation(summary = "Create a draft action plan for a course")
    public ResponseEntity<ApiResponse<ActionPlanResponse>> create(
            @PathVariable UUID courseId,
            @Valid @RequestBody CreateActionPlanRequest request) {

        var details = service.create(
                courseId,
                new CreatePlanCommand(
                        request.academicYearId(),
                        request.semesterId(),
                        request.courseOutcomeId(),
                        request.programOutcomeId(),
                        request.previousPlanId(),
                        request.calculationRunId(),
                        request.title(),
                        request.targetValue(),
                        request.attainedValue(),
                        request.observation(),
                        request.aiGenerated(),
                        request.sourceMetrics(),
                        request.aiMetadata()));
        URI location = URI.create("/api/action-plans/" + details.plan().id());
        return ResponseEntity.created(location).body(ApiResponse.of(ActionPlanResponse.from(details)));
    }

    @GetMapping("/api/action-plans/{planId}")
    @PreAuthorize("hasAnyAuthority('actionplan:read:course','actionplan:read:department')")
    @Operation(summary = "Get an action plan with its action items")
    public ApiResponse<ActionPlanResponse> get(@PathVariable UUID planId) {
        return ApiResponse.of(ActionPlanResponse.from(service.get(planId)));
    }

    @PutMapping(path = "/api/action-plans/{planId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('actionplan:write:course')")
    @Operation(summary = "Update a draft or returned action plan")
    public ApiResponse<ActionPlanResponse> update(
            @PathVariable UUID planId,
            @Valid @RequestBody UpdateActionPlanRequest request) {

        var details = service.update(
                planId,
                new UpdatePlanCommand(
                        request.semesterId(),
                        request.courseOutcomeId(),
                        request.programOutcomeId(),
                        request.previousPlanId(),
                        request.calculationRunId(),
                        request.title(),
                        request.targetValue(),
                        request.attainedValue(),
                        request.observation(),
                        request.aiGenerated(),
                        request.sourceMetrics(),
                        request.aiMetadata()));
        return ApiResponse.of(ActionPlanResponse.from(details));
    }

    @PostMapping(path = "/api/action-plans/{planId}/actions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('actionplan:write:course')")
    @Operation(summary = "Add a corrective action item to an editable action plan")
    public ApiResponse<ActionPlanActionResponse> addAction(
            @PathVariable UUID planId,
            @Valid @RequestBody AddActionItemRequest request) {

        var created = service.addAction(
                planId,
                new AddActionCommand(
                        request.sequenceNo(),
                        request.actionText(),
                        request.ownerUserId(),
                        request.dueDate(),
                        request.status(),
                        request.actionTaken(),
                        request.changeObserved()));
        return ApiResponse.of(ActionPlanActionResponse.from(created));
    }

    @PutMapping(path = "/api/action-plans/{planId}/actions/{actionId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('actionplan:write:course')")
    @Operation(summary = "Update an action item or record progress/outcomes on an approved plan")
    public ApiResponse<ActionPlanActionResponse> updateAction(
            @PathVariable UUID planId,
            @PathVariable UUID actionId,
            @Valid @RequestBody UpdateActionItemRequest request) {

        var updated = service.updateAction(
                planId,
                actionId,
                new UpdateActionCommand(
                        request.actionText(),
                        request.ownerUserId(),
                        request.dueDate(),
                        request.status(),
                        request.actionTaken(),
                        request.changeObserved()));
        return ApiResponse.of(ActionPlanActionResponse.from(updated));
    }

    @PostMapping("/api/action-plans/{planId}/submit")
    @PreAuthorize("hasAuthority('actionplan:submit:course')")
    @Operation(summary = "Submit an action plan for department review")
    public ApiResponse<ActionPlanResponse> submit(@PathVariable UUID planId) {
        return ApiResponse.of(ActionPlanResponse.from(service.submit(planId)));
    }

    @PostMapping(path = "/api/action-plans/{planId}/review", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('review:approve:department')")
    @Operation(summary = "Approve or return a submitted action plan")
    public ApiResponse<ActionPlanResponse> review(
            @PathVariable UUID planId,
            @Valid @RequestBody ReviewActionPlanRequest request) {
        return ApiResponse.of(ActionPlanResponse.from(
                service.review(planId, request.decision(), request.comments())));
    }

    @PostMapping("/api/action-plans/{planId}/close")
    @PreAuthorize("hasAuthority('actionplan:write:course')")
    @Operation(summary = "Close an approved action plan")
    public ApiResponse<ActionPlanResponse> close(@PathVariable UUID planId) {
        return ApiResponse.of(ActionPlanResponse.from(service.close(planId)));
    }
}
