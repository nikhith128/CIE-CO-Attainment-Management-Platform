package com.cie.attainment.excel;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.excel.MarksExcelParser.ParseResult;
import com.cie.attainment.excel.MarksExcelParser.ParsedCell;
import com.cie.attainment.excel.MarksExcelParser.ParsedStudentRow;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.jobs.ImportJobStatus;
import com.cie.attainment.jobs.ImportJobType;
import com.cie.attainment.marks.EntrySource;
import com.cie.attainment.marks.MarkStatus;
import com.cie.attainment.marks.MarksService;
import com.cie.attainment.marks.MarksService.MarkCellCommand;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.UsnNormalizer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional two-step Excel marks import: preview/validate (matching by normalized USN) then
 * atomic confirm ({@code FR-EXCEL-001..011}, {@code docs/10} §8).
 */
@Service
public class MarksImportService {

    private record StoredCell(
            UUID studentId, UUID questionId, BigDecimal obtainedMarks, MarkStatus status) {
    }

    private record StoredPayload(
            UUID assessmentId,
            int recognizedQuestionColumns,
            int readyRows,
            List<StoredCell> cells) {
    }

    private record StoredErrorSummary(
            List<RosterImportIssue> errors,
            List<RosterImportIssue> warnings) {
    }

    private final MarksExcelParser parser;
    private final ImportJobRepository importJobs;
    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final EnrollmentRepository enrollments;
    private final MarksService marksService;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public MarksImportService(
            MarksExcelParser parser,
            ImportJobRepository importJobs,
            AssessmentRepository assessments,
            AssessmentQuestionRepository questions,
            EnrollmentRepository enrollments,
            MarksService marksService,
            AuthorizationService authorization,
            AuditService audit,
            ObjectMapper objectMapper,
            Clock clock) {
        this.parser = parser;
        this.importJobs = importJobs;
        this.assessments = assessments;
        this.questions = questions;
        this.enrollments = enrollments;
        this.marksService = marksService;
        this.authorization = authorization;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public MarksImportPreview previewImport(
            UUID assessmentId,
            String sheetName,
            String idempotencyKey,
            String fileName,
            String contentType,
            byte[] fileBytes) {

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ApiException(
                    ErrorCode.IDEMPOTENCY_KEY_REQUIRED,
                    "Idempotency-Key header is required for imports.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Assessment assessment = assessments.findById(institutionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("Assessment", assessmentId));
        authorization.requireCourse(
                Permission.MARKS_WRITE, assessment.courseId(), assessment.departmentId());
        ensureMutable(assessment);

        String normalizedKey = idempotencyKey.strip();
        String fileHash = ExcelWorkbookSupport.sha256Hex(fileBytes);
        Optional<ImportJob> existingJob = importJobs.findByIdempotencyKey(institutionId, normalizedKey);
        if (existingJob.isPresent()) {
            ImportJob job = existingJob.get();
            if (!fileHash.equals(job.fileHash()) || !assessmentId.equals(job.assessmentId())) {
                throw new ConflictException(
                        ErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "Idempotency-Key was already used with a different import payload.");
            }
            return toPreview(job);
        }

        List<AssessmentQuestion> questionList = questions.findByAssessmentId(assessmentId);
        if (questionList.isEmpty()) {
            throw new ApiException(
                    ErrorCode.ASSESSMENT_INCOMPLETE,
                    "Assessment has no questions configured for marks import.");
        }

        ParseResult parsed = parser.parse(fileBytes, fileName, sheetName, questionList);
        List<RosterImportIssue> errors = new ArrayList<>(parsed.errors());
        List<RosterImportIssue> warnings = new ArrayList<>();

        Map<String, CourseEnrollment> rosterByUsn = enrollments
                .findCourseRoster(
                        institutionId,
                        assessment.courseId(),
                        assessment.academicYearId(),
                        assessment.semesterId(),
                        assessment.sectionId(),
                        EnrollmentStatus.ACTIVE,
                        PageRequest.of(0, 2000))
                .getContent()
                .stream()
                .collect(Collectors.toMap(
                        e -> UsnNormalizer.normalize(e.usn(), "usn"),
                        Function.identity(),
                        (a, b) -> a));

        List<StoredCell> readyCells = new ArrayList<>();
        int readyRows = 0;
        for (ParsedStudentRow row : parsed.validRows()) {
            CourseEnrollment enrolled = rosterByUsn.get(row.usn());
            if (enrolled == null) {
                errors.add(new RosterImportIssue(
                        row.rowNumber(),
                        "USN",
                        "ROSTER_UNKNOWN_STUDENT",
                        "Student '" + row.usn() + "' is not enrolled in this assessment offering."));
                continue;
            }
            readyRows++;
            for (ParsedCell cell : row.cells()) {
                readyCells.add(new StoredCell(
                        enrolled.studentId(), cell.questionId(), cell.obtainedMarks(), cell.status()));
            }
        }

        UUID jobId = UUID.randomUUID();
        StoredPayload payload = new StoredPayload(
                assessmentId, parsed.recognizedQuestionColumns(), readyRows, readyCells);
        StoredErrorSummary errorSummary = new StoredErrorSummary(errors, warnings);

        ImportJob job = new ImportJob(
                jobId,
                institutionId,
                assessment.courseId(),
                assessmentId,
                actorId,
                ImportJobType.CIE_MARKS,
                fileName == null ? "marks.xlsx" : fileName.strip(),
                contentType,
                fileBytes == null ? 0L : (long) fileBytes.length,
                fileHash,
                null,
                parsed.sheetName(),
                normalizedKey,
                ImportJobStatus.PREVIEW,
                parsed.totalRows(),
                0,
                warnings.size(),
                errors.size(),
                writeJson(errorSummary),
                writeJson(payload),
                null,
                null,
                null,
                null);
        importJobs.insert(job, actorId);

        audit.record(
                AuditAction.IMPORT,
                "import_jobs",
                jobId,
                null,
                Map.<String, Object>of(
                        "assessmentId", assessmentId,
                        "courseId", assessment.courseId(),
                        "totalRows", parsed.totalRows(),
                        "failedRows", errors.size()),
                "MARKS_IMPORT_PREVIEW");

        return new MarksImportPreview(
                jobId,
                assessmentId,
                ImportJobStatus.PREVIEW,
                parsed.sheetName(),
                parsed.totalRows(),
                readyRows,
                parsed.recognizedQuestionColumns(),
                readyCells.size(),
                warnings.size(),
                errors.size(),
                errors,
                warnings);
    }

    @Transactional
    public MarksImportPreview confirmImport(UUID jobId) {
        if (jobId == null) {
            throw new ValidationException("jobId", "jobId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        ImportJob job = importJobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("ImportJob", jobId));

        if (job.importType() != ImportJobType.CIE_MARKS || job.assessmentId() == null) {
            throw new ValidationException("jobId", "Import job is not a marks import.");
        }

        Assessment assessment = assessments.findById(institutionId, job.assessmentId())
                .orElseThrow(() -> new NotFoundException("Assessment", job.assessmentId()));
        authorization.requireCourse(
                Permission.MARKS_WRITE, assessment.courseId(), assessment.departmentId());
        ensureMutable(assessment);

        if (job.status() == ImportJobStatus.COMPLETED) {
            return toPreview(job);
        }
        if (job.status() != ImportJobStatus.PREVIEW) {
            throw new ConflictException(
                    "Import job in status '" + job.status() + "' cannot be confirmed.");
        }
        if (job.failedRows() > 0) {
            throw new PolicyException(
                    ErrorCode.VALIDATION_FAILED,
                    "Import job has validation errors and cannot be confirmed.");
        }

        StoredPayload payload = readJson(job.sourceMetadataJson(), StoredPayload.class);
        Instant startedAt = clock.instant();

        List<MarkCellCommand> commands = payload.cells().stream()
                .map(c -> new MarkCellCommand(
                        c.studentId(),
                        c.questionId(),
                        c.obtainedMarks(),
                        c.status(),
                        EntrySource.IMPORT,
                        null))
                .toList();

        marksService.saveImportedMarks(institutionId, assessment, commands, jobId, actorId);

        Instant completedAt = clock.instant();
        if (completedAt.isBefore(startedAt)) {
            completedAt = startedAt;
        }
        importJobs.updateStatus(
                institutionId,
                jobId,
                ImportJobStatus.COMPLETED,
                payload.readyRows(),
                job.warningRows(),
                0,
                job.errorSummaryJson(),
                startedAt,
                completedAt,
                actorId);

        audit.record(
                AuditAction.IMPORT,
                "import_jobs",
                jobId,
                null,
                Map.<String, Object>of(
                        "assessmentId", assessment.id(),
                        "courseId", assessment.courseId(),
                        "importedRows", payload.readyRows(),
                        "importedCells", commands.size()),
                "MARKS_IMPORT_CONFIRMED");

        StoredErrorSummary summary = readJson(job.errorSummaryJson(), StoredErrorSummary.class);
        return new MarksImportPreview(
                jobId,
                assessment.id(),
                ImportJobStatus.COMPLETED,
                job.sheetName(),
                job.totalRows(),
                payload.readyRows(),
                payload.recognizedQuestionColumns(),
                commands.size(),
                job.warningRows(),
                0,
                summary.errors(),
                summary.warnings());
    }

    private MarksImportPreview toPreview(ImportJob job) {
        StoredErrorSummary summary = job.errorSummaryJson() == null
                ? new StoredErrorSummary(List.of(), List.of())
                : readJson(job.errorSummaryJson(), StoredErrorSummary.class);
        StoredPayload payload = job.sourceMetadataJson() == null
                ? new StoredPayload(job.assessmentId(), 0, 0, List.of())
                : readJson(job.sourceMetadataJson(), StoredPayload.class);
        return new MarksImportPreview(
                job.id(),
                job.assessmentId(),
                job.status(),
                job.sheetName(),
                job.totalRows(),
                payload.readyRows(),
                payload.recognizedQuestionColumns(),
                payload.cells().size(),
                job.warningRows(),
                job.failedRows(),
                summary.errors(),
                summary.warnings());
    }

    private void ensureMutable(Assessment assessment) {
        if (assessment.status() == AssessmentStatus.LOCKED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_LOCKED,
                    "Assessment is locked; unlock before importing marks.");
        }
        if (assessment.status() == AssessmentStatus.ARCHIVED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE,
                    "Archived assessments cannot import marks.");
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize marks import metadata.", ex);
        }
    }

    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize marks import metadata.", ex);
        }
    }
}
