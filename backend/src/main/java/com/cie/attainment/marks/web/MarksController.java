package com.cie.attainment.marks.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.marks.MarksService;
import com.cie.attainment.marks.MarksService.MarkCellCommand;
import com.cie.attainment.marks.MarksService.SaveMarksCommand;
import com.cie.attainment.marks.web.dto.MarksGridResponse;
import com.cie.attainment.marks.web.dto.SaveMarksRequest;
import com.cie.attainment.marks.web.dto.SaveMarksResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Marks grid read, bulk save (`PUT`), and partial save (`PATCH`) endpoints (`docs/10` §6.4). */
@RestController
@RequestMapping(
        path = "/api/assessments/{assessmentId}/marks",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Marks", description = "Assessment marks grid, Excel import/export and attendance")
public class MarksController {

    private final MarksService marks;

    public MarksController(MarksService marks) {
        this.marks = marks;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('marks:read:course')")
    @Operation(summary = "Read assessment marks grid with distinct mark states")
    public ApiResponse<MarksGridResponse> getMarks(@PathVariable UUID assessmentId) {
        return ApiResponse.of(MarksGridResponse.from(marks.getMarksGrid(assessmentId)));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('marks:write:course')")
    @Operation(summary = "Bulk save assessment marks with idempotency and optimistic concurrency")
    public ApiResponse<SaveMarksResponse> saveAll(
            @PathVariable UUID assessmentId,
            @RequestHeader(name = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody SaveMarksRequest request) {
        return ApiResponse.of(
                SaveMarksResponse.from(marks.saveMarks(assessmentId, toCommand(request), ifMatch, false)));
    }

    @PatchMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('marks:write:course')")
    @Operation(summary = "Partially save changed assessment mark cells")
    public ApiResponse<SaveMarksResponse> patchSome(
            @PathVariable UUID assessmentId,
            @RequestHeader(name = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody SaveMarksRequest request) {
        return ApiResponse.of(
                SaveMarksResponse.from(marks.saveMarks(assessmentId, toCommand(request), ifMatch, true)));
    }

    private static SaveMarksCommand toCommand(SaveMarksRequest request) {
        List<MarkCellCommand> cells = request.marks().stream()
                .map(m -> new MarkCellCommand(
                        m.studentId(),
                        m.questionId(),
                        m.obtainedMarks(),
                        m.status(),
                        m.entrySource(),
                        m.remarks()))
                .toList();
        return new SaveMarksCommand(request.version(), cells);
    }
}
