package com.cie.attainment.excel.web;

import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.excel.RosterImportPreview;
import com.cie.attainment.excel.UserImportService;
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

/** Bulk user import endpoints (FR-USER-006). */
@RestController
@Tag(name = "Users", description = "User administration, role grants and account unlock")
public class UserImportController {

    private final UserImportService userImport;

    public UserImportController(UserImportService userImport) {
        this.userImport = userImport;
    }

    @PostMapping(
            path = "/api/users/import",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Upload and preview a bulk user Excel workbook")
    public ApiResponse<RosterImportPreview> preview(
            @RequestParam(required = false) String sheetName,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestPart("file") MultipartFile file) {

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new ValidationException("file", "Unable to read uploaded file.");
        }

        return ApiResponse.of(userImport.previewImport(
                sheetName, idempotencyKey, file.getOriginalFilename(), file.getContentType(), bytes));
    }

    @PostMapping(
            path = "/api/users/import/{jobId}/confirm",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Transactionally commit a validated user import job")
    public ApiResponse<RosterImportPreview> confirm(@PathVariable UUID jobId) {
        return ApiResponse.of(userImport.confirmImport(jobId));
    }
}
