package com.cie.attainment.student.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentService;
import com.cie.attainment.student.StudentStatus;
import com.cie.attainment.student.web.dto.CreateStudentRequest;
import com.cie.attainment.student.web.dto.StudentResponse;
import com.cie.attainment.student.web.dto.UpdateStudentRequest;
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

/** Student master endpoints. */
@RestController
@RequestMapping(path = "/api/students", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Students", description = "Student master records and course roster enrollment")
public class StudentController {

    private static final Set<String> SORTABLE =
            Set.of("id", "usn", "fullName", "status", "admissionYear", "createdAt", "updatedAt");

    private final StudentService students;

    public StudentController(StudentService students) {
        this.students = students;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Search and list students in the caller's institution")
    public PageResponse<StudentResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) StudentStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("usn"), Sort.Order.asc("id")));
        return PageResponse.from(
                students.list(search, departmentId, status, pageable).map(StudentResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('student:manage:institution')")
    @Operation(summary = "Create a student record keyed by normalized USN")
    public ApiResponse<StudentResponse> create(@Valid @RequestBody CreateStudentRequest request) {
        Student created = students.create(
                request.departmentId(),
                request.usn(),
                request.fullName(),
                request.email(),
                request.admissionYear(),
                request.currentSemesterId(),
                request.status());
        return ApiResponse.of(StudentResponse.from(created));
    }

    @GetMapping("/{studentId}")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Get student master details")
    public ApiResponse<StudentResponse> get(@PathVariable UUID studentId) {
        return ApiResponse.of(StudentResponse.from(students.get(studentId)));
    }

    @PatchMapping(path = "/{studentId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('student:manage:institution')")
    @Operation(summary = "Update mutable student master attributes")
    public ApiResponse<StudentResponse> update(
            @PathVariable UUID studentId,
            @Valid @RequestBody UpdateStudentRequest request) {

        Student updated = students.update(
                studentId,
                request.departmentId(),
                request.fullName(),
                request.email(),
                request.admissionYear(),
                request.currentSemesterId(),
                request.status());
        return ApiResponse.of(StudentResponse.from(updated));
    }
}
