package com.cie.attainment.course.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseService;
import com.cie.attainment.course.web.dto.CourseResponse;
import com.cie.attainment.course.web.dto.CreateCourseRequest;
import com.cie.attainment.course.web.dto.UpdateCourseRequest;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Course-catalogue list and create endpoints. */
@RestController
@RequestMapping(path = "/api/courses", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Courses", description = "Course catalogue setup")
public class CourseController {

    private static final Set<String> SORTABLE =
            Set.of("id", "code", "title", "credits", "createdAt", "updatedAt");

    private final CourseService courses;

    public CourseController(CourseService courses) {
        this.courses = courses;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('course:read')")
    @Operation(summary = "List courses, optionally filtered by department")
    public PageResponse<CourseResponse> list(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.asc("code"), Sort.Order.asc("id")));
        return PageResponse.from(courses.list(departmentId, pageable).map(CourseResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('course:create')")
    @Operation(summary = "Create a course-catalogue entry")
    public ApiResponse<CourseResponse> create(@Valid @RequestBody CreateCourseRequest request) {

        Course created = courses.create(
                request.departmentId(),
                request.code(),
                request.title(),
                request.credits(),
                request.courseType(),
                request.expectedCoCount());
        return ApiResponse.of(CourseResponse.from(created));
    }

    @GetMapping("/{courseId}")
    @PreAuthorize("hasAnyAuthority('course:read:course', 'course:read:department')")
    @Operation(summary = "Get course details")
    public ApiResponse<CourseResponse> get(@PathVariable UUID courseId) {
        return ApiResponse.of(CourseResponse.from(courses.get(courseId)));
    }

    @PatchMapping(path = "/{courseId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('course:update:course')")
    @Operation(summary = "Update mutable course attributes")
    public ApiResponse<CourseResponse> update(
            @PathVariable UUID courseId,
            @Valid @RequestBody UpdateCourseRequest request) {

        Course updated = courses.update(
                courseId,
                request.title(),
                request.credits(),
                request.courseType(),
                request.expectedCoCount());
        return ApiResponse.of(CourseResponse.from(updated));
    }
}
