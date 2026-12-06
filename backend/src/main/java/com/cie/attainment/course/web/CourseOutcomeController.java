package com.cie.attainment.course.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeService;
import com.cie.attainment.course.web.dto.CourseOutcomeResponse;
import com.cie.attainment.course.web.dto.CreateCourseOutcomeRequest;
import com.cie.attainment.course.web.dto.ReorderCourseOutcomesRequest;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Course-outcome endpoints for a course (configurable CO count). */
@RestController
@RequestMapping(
        path = "/api/courses/{courseId}/cos",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Courses", description = "Course catalogue, faculty assignment and outcomes")
public class CourseOutcomeController {

    private static final Set<String> SORTABLE =
            Set.of("id", "coNumber", "coCode", "createdAt", "updatedAt");

    private final CourseOutcomeService outcomes;

    public CourseOutcomeController(CourseOutcomeService outcomes) {
        this.outcomes = outcomes;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('course:read:course', 'course:read:department')")
    @Operation(summary = "List course outcomes ordered by CO number")
    public PageResponse<CourseOutcomeResponse> list(
            @PathVariable UUID courseId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.asc("coNumber"), Sort.Order.asc("id")));
        return PageResponse.from(outcomes.list(courseId, pageable).map(CourseOutcomeResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('course:update:course')")
    @Operation(summary = "Add a course outcome to a course")
    public ApiResponse<CourseOutcomeResponse> create(
            @PathVariable UUID courseId,
            @Valid @RequestBody CreateCourseOutcomeRequest request) {

        CourseOutcome created = outcomes.create(
                courseId,
                request.coCode(),
                request.coNumber(),
                request.statement(),
                request.targetValue());
        return ApiResponse.of(CourseOutcomeResponse.from(created));
    }

    @PutMapping(path = "/reorder", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('course:update:course')")
    @Operation(summary = "Reorder and optionally recode course outcomes")
    public ApiResponse<List<CourseOutcomeResponse>> reorder(
            @PathVariable UUID courseId,
            @Valid @RequestBody ReorderCourseOutcomesRequest request) {

        List<CourseOutcomeService.ReorderCommand> commands = request.items().stream()
                .map(item -> new CourseOutcomeService.ReorderCommand(
                        item.id(), item.coNumber(), item.coCode()))
                .toList();
        List<CourseOutcomeResponse> updated = outcomes.reorder(courseId, commands).stream()
                .map(CourseOutcomeResponse::from)
                .toList();
        return ApiResponse.of(updated);
    }
}
