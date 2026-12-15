package com.cie.attainment.marks.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.marks.AttendanceService;
import com.cie.attainment.marks.AttendanceService.AttendanceItemCommand;
import com.cie.attainment.marks.AttendanceService.SaveAttendanceCommand;
import com.cie.attainment.marks.web.dto.AttendanceResponse;
import com.cie.attainment.marks.web.dto.SaveAttendanceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Conducted and attended class counts per course offering ({@code docs/10} §6.4). */
@RestController
@RequestMapping(
        path = "/api/courses/{courseId}/attendance",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Marks", description = "Assessment marks grid, Excel import/export and attendance")
public class AttendanceController {

    private final AttendanceService attendance;

    public AttendanceController(AttendanceService attendance) {
        this.attendance = attendance;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('attendance:read:course')")
    @Operation(summary = "Read student attendance counts and derived percentages for a course offering")
    public ApiResponse<AttendanceResponse> getAttendance(
            @PathVariable UUID courseId,
            @RequestParam UUID academicYearId,
            @RequestParam UUID semesterId,
            @RequestParam(required = false) UUID assessmentId) {
        return ApiResponse.of(AttendanceResponse.from(
                attendance.getAttendance(courseId, academicYearId, semesterId, assessmentId)));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('attendance:write:course')")
    @Operation(summary = "Save student attendance counts for a course offering")
    public ApiResponse<AttendanceResponse> saveAttendance(
            @PathVariable UUID courseId,
            @RequestHeader(name = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody SaveAttendanceRequest request) {
        List<AttendanceItemCommand> items = request.records().stream()
                .map(r -> new AttendanceItemCommand(
                        r.studentId(),
                        r.classesConducted(),
                        r.classesAttended(),
                        r.entrySource()))
                .toList();
        SaveAttendanceCommand command = new SaveAttendanceCommand(
                request.academicYearId(),
                request.semesterId(),
                request.assessmentId(),
                request.version(),
                items);
        return ApiResponse.of(AttendanceResponse.from(
                attendance.saveAttendance(courseId, command, ifMatch)));
    }
}
