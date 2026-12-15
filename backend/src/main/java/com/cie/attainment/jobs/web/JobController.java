package com.cie.attainment.jobs.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.jobs.ImportJobStatus;
import com.cie.attainment.jobs.ImportJobType;
import com.cie.attainment.jobs.JobService;
import com.cie.attainment.jobs.web.dto.JobResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Async import/background job endpoints. */
@RestController
@RequestMapping(path = "/api/jobs", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Jobs", description = "Background import and processing jobs")
public class JobController {

    private static final Set<String> SORTABLE =
            Set.of("id", "status", "importType", "createdAt", "updatedAt");

    private final JobService jobs;
    private final ObjectMapper objectMapper;

    public JobController(JobService jobs, ObjectMapper objectMapper) {
        this.jobs = jobs;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('job:manage:institution')")
    @Operation(summary = "List import and processing jobs in the caller's institution")
    public PageResponse<JobResponse> list(
            @RequestParam(required = false) ImportJobType importType,
            @RequestParam(required = false) ImportJobStatus status,
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return PageResponse.from(
                jobs.list(importType, status, courseId, pageable)
                        .map(job -> JobResponse.from(job, objectMapper)));
    }

    @GetMapping("/{jobId}")
    @Operation(summary = "Get job status and summary")
    public ApiResponse<JobResponse> get(@PathVariable UUID jobId) {
        return ApiResponse.of(JobResponse.from(jobs.get(jobId), objectMapper));
    }

    @PostMapping("/{jobId}/cancel")
    @Operation(summary = "Cancel a queued or preview import job")
    public ApiResponse<JobResponse> cancel(@PathVariable UUID jobId) {
        return ApiResponse.of(JobResponse.from(jobs.cancel(jobId), objectMapper));
    }
}
