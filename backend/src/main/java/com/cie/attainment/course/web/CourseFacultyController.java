package com.cie.attainment.course.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.course.CourseFacultyAssignment;
import com.cie.attainment.course.CourseFacultyService;
import com.cie.attainment.course.web.dto.AssignCourseFacultyRequest;
import com.cie.attainment.course.web.dto.CourseFacultyResponse;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Faculty-assignment endpoints for a course. */
@RestController
@RequestMapping(
        path = "/api/courses/{courseId}/faculty",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Courses", description = "Course catalogue, faculty assignment and outcomes")
public class CourseFacultyController {

    private static final Set<String> SORTABLE =
            Set.of("id", "facultyName", "createdAt", "updatedAt");

    private final CourseFacultyService courseFaculty;

    public CourseFacultyController(CourseFacultyService courseFaculty) {
        this.courseFaculty = courseFaculty;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('course:read:course', 'course:read:department')")
    @Operation(summary = "List faculty assigned to a course")
    public PageResponse<CourseFacultyResponse> list(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.asc("facultyName"), Sort.Order.asc("id")));
        return PageResponse.from(courseFaculty
                .list(courseId, academicYearId, semesterId, sectionId, pageable)
                .map(CourseFacultyResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('course:update:course')")
    @Operation(summary = "Assign a faculty user to a course offering")
    public ApiResponse<CourseFacultyResponse> assign(
            @PathVariable UUID courseId,
            @Valid @RequestBody AssignCourseFacultyRequest request) {

        CourseFacultyAssignment created = courseFaculty.assign(
                courseId,
                request.facultyUserId(),
                request.academicYearId(),
                request.semesterId(),
                request.sectionId());
        return ApiResponse.of(CourseFacultyResponse.from(created));
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('course:update:course')")
    @Operation(summary = "Remove faculty assignment(s) from a course")
    public void unassign(
            @PathVariable UUID courseId,
            @PathVariable UUID userId,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) String reason) {

        courseFaculty.unassign(courseId, userId, academicYearId, semesterId, sectionId, reason);
    }
}
