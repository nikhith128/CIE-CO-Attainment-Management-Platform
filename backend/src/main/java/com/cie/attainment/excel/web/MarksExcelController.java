package com.cie.attainment.excel.web;

import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.excel.MarksExportService;
import com.cie.attainment.excel.MarksExportService.ExportedWorkbook;
import com.cie.attainment.excel.MarksImportPreview;
import com.cie.attainment.excel.MarksImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Marks Excel import preview and sanitized `.xlsx` export endpoints (`docs/10` §6.4 & §8). */
@RestController
@Tag(name = "Marks", description = "Assessment marks grid, Excel import/export and attendance")
public class MarksExcelController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final MarksImportService marksImport;
    private final MarksExportService marksExport;

    public MarksExcelController(MarksImportService marksImport, MarksExportService marksExport) {
        this.marksImport = marksImport;
        this.marksExport = marksExport;
    }

    @PostMapping(
            path = "/api/assessments/{assessmentId}/import",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('marks:write:course')")
    @Operation(summary = "Upload and preview an assessment marks Excel workbook")
    public ApiResponse<MarksImportPreview> previewImport(
            @PathVariable UUID assessmentId,
            @RequestParam(required = false) String sheetName,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestPart("file") MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("file", "Unable to read uploaded file.");
        }

        MarksImportPreview preview = marksImport.previewImport(
                assessmentId,
                sheetName,
                idempotencyKey,
                file.getOriginalFilename(),
                file.getContentType(),
                bytes);
        return ApiResponse.of(preview);
    }

    @GetMapping(path = "/api/assessments/{assessmentId}/marks/export")
    @PreAuthorize("hasAuthority('marks:read:course')")
    @Operation(summary = "Export current assessment marks as a formula-safe Excel workbook")
    public ResponseEntity<byte[]> exportMarks(@PathVariable UUID assessmentId) {
        ExportedWorkbook workbook = marksExport.exportMarksWorkbook(assessmentId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(workbook.fileName()).build());
        return ResponseEntity.ok().headers(headers).body(workbook.content());
    }
}
