package com.cie.attainment.reporting.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.reporting.ExportJob;
import com.cie.attainment.reporting.ExportJobService;
import com.cie.attainment.reporting.ReportSnapshotService;
import com.cie.attainment.reporting.ReportType;
import com.cie.attainment.reporting.StudentSelfReportService;
import com.cie.attainment.reporting.StudentSelfReportService.StudentCourseReportView;
import com.cie.attainment.reporting.web.dto.CreateSnapshotRequest;
import com.cie.attainment.reporting.web.dto.ExportJobResponse;
import com.cie.attainment.reporting.web.dto.ReportSnapshotResponse;
import com.cie.attainment.reporting.web.dto.StartExportRequest;
import com.cie.attainment.reporting.web.dto.UpdateSnapshotStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Reporting", description = "Immutable report snapshots and asynchronous export jobs")
public class ReportController {

    private static final Set<String> SORTABLE = Set.of("id", "versionNo", "generatedAt", "status", "reportType");

    private final ReportSnapshotService snapshots;
    private final ExportJobService exports;
    private final StudentSelfReportService studentReports;

    public ReportController(
            ReportSnapshotService snapshots,
            ExportJobService exports,
            StudentSelfReportService studentReports) {
        this.snapshots = snapshots;
        this.exports = exports;
        this.studentReports = studentReports;
    }

    @GetMapping("/api/courses/{courseId}/report-snapshots")
    @PreAuthorize("hasAnyAuthority('report:read:course','report:read:department')")
    @Operation(summary = "List frozen report snapshots for a course")
    public PageResponse<ReportSnapshotResponse> listSnapshots(
            @PathVariable UUID courseId,
            @RequestParam(required = false) ReportType reportType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.desc("generatedAt"), Sort.Order.asc("id")));
        return PageResponse.from(
                snapshots.listByCourse(courseId, reportType, pageable).map(ReportSnapshotResponse::from));
    }

    @PostMapping(path = "/api/courses/{courseId}/report-snapshots", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('report:export:course')")
    @Operation(summary = "Freeze an immutable report snapshot from an existing calculation run")
    public ResponseEntity<ApiResponse<ReportSnapshotResponse>> freezeSnapshot(
            @PathVariable UUID courseId,
            @Valid @RequestBody CreateSnapshotRequest request) {

        var created = snapshots.freezeCourseSnapshot(courseId, request.reportType(), request.calculationRunId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(ReportSnapshotResponse.from(created)));
    }

    @GetMapping("/api/report-snapshots/{snapshotId}")
    @PreAuthorize("hasAnyAuthority('report:read:course','report:read:department')")
    @Operation(summary = "Get a report snapshot by id")
    public ApiResponse<ReportSnapshotResponse> getSnapshot(@PathVariable UUID snapshotId) {
        return ApiResponse.of(ReportSnapshotResponse.from(snapshots.get(snapshotId)));
    }

    @PostMapping(path = "/api/report-snapshots/{snapshotId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('review:approve:department')")
    @Operation(summary = "Review, approve, or archive a report snapshot")
    public ApiResponse<ReportSnapshotResponse> updateSnapshotStatus(
            @PathVariable UUID snapshotId,
            @Valid @RequestBody UpdateSnapshotStatusRequest request) {
        return ApiResponse.of(ReportSnapshotResponse.from(snapshots.updateStatus(snapshotId, request.status())));
    }

    @PostMapping(path = "/api/reports/export", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('report:export:course')")
    @Operation(summary = "Start a report export job (XLSX, CSV, or PDF) for an HOD-approved snapshot")
    public ResponseEntity<ApiResponse<ExportJobResponse>> startExport(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody StartExportRequest request) {

        ExportJob job = exports.startExport(
                request.courseId(),
                request.reportType(),
                request.format(),
                request.reportSnapshotId(),
                request.calculationRunId(),
                idempotencyKey);
        return ResponseEntity.accepted().body(ApiResponse.of(ExportJobResponse.from(job)));
    }

    @GetMapping("/api/report-jobs/{jobId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get report export job status")
    public ApiResponse<ExportJobResponse> getJob(@PathVariable UUID jobId) {
        return ApiResponse.of(ExportJobResponse.from(exports.getJob(jobId)));
    }

    @GetMapping("/api/report-jobs/{jobId}/download")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Download generated export file for a completed job")
    public ResponseEntity<byte[]> download(@PathVariable UUID jobId) {
        ExportJobService.DownloadedExport file = exports.download(jobId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.format().mediaType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.fileName()).build());
        return new ResponseEntity<>(file.content(), headers, HttpStatus.OK);
    }

    @GetMapping("/api/students/{studentId}/courses/{courseId}/report")
    @PreAuthorize("hasAnyAuthority('report:read:self','report:read:course')")
    @Operation(summary = "[PROVISIONAL OQ-11] Individual student course report (disabled by default)")
    public ApiResponse<StudentCourseReportView> getStudentSelfReport(
            @PathVariable UUID studentId,
            @PathVariable UUID courseId) {
        return ApiResponse.of(studentReports.getStudentCourseReport(studentId, courseId));
    }
}
