package com.cie.attainment.excel.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.excel.ImportJobConfirmService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Unified transactional confirm endpoint for validated roster and marks import jobs. */
@RestController
@Tag(name = "Jobs", description = "Asynchronous import/export job tracking and confirmation")
public class ImportJobConfirmController {

    private final ImportJobConfirmService importJobConfirmService;

    public ImportJobConfirmController(ImportJobConfirmService importJobConfirmService) {
        this.importJobConfirmService = importJobConfirmService;
    }

    @PostMapping(
            path = "/api/import-jobs/{jobId}/confirm",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('roster:write:course', 'marks:write:course')")
    @Operation(summary = "Transactionally commit a validated roster or marks import job")
    public ApiResponse<Object> confirm(@PathVariable UUID jobId) {
        return ApiResponse.of(importJobConfirmService.confirm(jobId));
    }
}
