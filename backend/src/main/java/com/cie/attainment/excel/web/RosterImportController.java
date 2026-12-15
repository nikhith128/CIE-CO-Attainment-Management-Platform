package com.cie.attainment.excel.web;

import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.excel.RosterImportPreview;
import com.cie.attainment.excel.RosterImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Two-step Excel roster import endpoints (`docs/10` §6.2 & §8). */
@RestController
@Tag(name = "Students", description = "Student master records and course roster enrollment")
public class RosterImportController {

    private final RosterImportService rosterImport;

    public RosterImportController(RosterImportService rosterImport) {
        this.rosterImport = rosterImport;
    }

    @PostMapping(
            path = "/api/courses/{courseId}/students/import",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('roster:write:course')")
    @Operation(summary = "Upload and preview a course roster Excel workbook")
    public ApiResponse<RosterImportPreview> preview(
            @PathVariable UUID courseId,
            @RequestParam UUID academicYearId,
            @RequestParam UUID semesterId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) String sheetName,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestPart("file") MultipartFile file) {

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new ValidationException("file", "Unable to read uploaded file.");
        }

        RosterImportPreview preview = rosterImport.previewImport(
                courseId,
                academicYearId,
                semesterId,
                sectionId,
                sheetName,
                idempotencyKey,
                file.getOriginalFilename(),
                file.getContentType(),
                bytes);
        return ApiResponse.of(preview);
    }

    @PostMapping(
            path = "/api/import-jobs/{jobId}/confirm",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('roster:write:course')")
    @Operation(summary = "Transactionally commit a validated import job")
    public ApiResponse<RosterImportPreview> confirm(@PathVariable UUID jobId) {
        return ApiResponse.of(rosterImport.confirmImport(jobId));
    }
}
