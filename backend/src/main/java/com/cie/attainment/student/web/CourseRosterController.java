package com.cie.attainment.student.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.CourseRosterService;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.web.dto.CourseEnrollmentResponse;
import com.cie.attainment.student.web.dto.EnrollStudentRequest;
import com.cie.attainment.student.web.dto.UpdateEnrollmentStatusRequest;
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

/** Course roster and enrollment endpoints. */
@RestController
@RequestMapping(
        path = "/api/courses/{courseId}/students",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Students", description = "Student master records and course roster enrollment")
public class CourseRosterController {

    private static final Set<String> SORTABLE =
            Set.of("id", "usn", "fullName", "status", "createdAt", "updatedAt");

    private final CourseRosterService roster;

    public CourseRosterController(CourseRosterService roster) {
        this.roster = roster;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('roster:read:course')")
    @Operation(summary = "List enrolled students for a course")
    public PageResponse<CourseEnrollmentResponse> list(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("usn"), Sort.Order.asc("id")));
        return PageResponse.from(
                roster.list(courseId, academicYearId, semesterId, sectionId, status, pageable)
                        .map(CourseEnrollmentResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('roster:write:course')")
    @Operation(summary = "Enroll an active student in a course offering")
    public ApiResponse<CourseEnrollmentResponse> enroll(
            @PathVariable UUID courseId,
            @Valid @RequestBody EnrollStudentRequest request) {

        CourseEnrollment created = roster.enroll(
                courseId,
                request.studentId(),
                request.usn(),
                request.academicYearId(),
                request.semesterId(),
                request.sectionId(),
                request.enrollmentDate());
        return ApiResponse.of(CourseEnrollmentResponse.from(created));
    }

    @PatchMapping(path = "/{enrollmentId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('roster:write:course')")
    @Operation(summary = "Update a student's course enrollment status without deleting history")
    public ApiResponse<CourseEnrollmentResponse> updateStatus(
            @PathVariable UUID courseId,
            @PathVariable UUID enrollmentId,
            @Valid @RequestBody UpdateEnrollmentStatusRequest request) {

        CourseEnrollment updated = roster.updateStatus(
                courseId, enrollmentId, request.status(), request.reason());
        return ApiResponse.of(CourseEnrollmentResponse.from(updated));
    }
}
