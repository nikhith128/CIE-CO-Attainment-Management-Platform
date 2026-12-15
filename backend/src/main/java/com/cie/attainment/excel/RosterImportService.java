package com.cie.attainment.excel;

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
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.excel.RosterExcelParser.ParseResult;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.jobs.ImportJobStatus;
import com.cie.attainment.jobs.ImportJobType;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional two-step roster Excel import: preview/validate then atomic confirm (FR-STU-003,
 * FR-STU-007, {@code docs/10} §8).
 */
@Service
public class RosterImportService {

    private record StoredPayload(
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            List<RosterImportRow> rows,
            List<RosterImportIssue> warnings) {
    }

    private record StoredErrorSummary(
            List<RosterImportIssue> errors,
            List<RosterImportIssue> warnings) {
    }

    private final RosterExcelParser parser;
    private final ImportJobRepository importJobs;
    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final CourseRepository courses;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final SectionRepository sections;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RosterImportService(
            RosterExcelParser parser,
            ImportJobRepository importJobs,
            StudentRepository students,
            EnrollmentRepository enrollments,
            CourseRepository courses,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            SectionRepository sections,
            AuthorizationService authorization,
            AuditService audit,
            ObjectMapper objectMapper,
            Clock clock) {
        this.parser = parser;
        this.importJobs = importJobs;
        this.students = students;
        this.enrollments = enrollments;
        this.courses = courses;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.sections = sections;
        this.authorization = authorization;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public RosterImportPreview previewImport(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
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
        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        if (academicYearId == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        if (semesterId == null) {
            throw new ValidationException("semesterId", "semesterId is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ROSTER_WRITE, course.id(), course.departmentId());

        String normalizedKey = idempotencyKey.strip();
        String fileHash = ExcelWorkbookSupport.sha256Hex(fileBytes);

        Optional<ImportJob> existingJob = importJobs.findByIdempotencyKey(institutionId, normalizedKey);
        if (existingJob.isPresent()) {
            ImportJob job = existingJob.get();
            if (!fileHash.equals(job.fileHash()) || !courseId.equals(job.courseId())) {
                throw new ConflictException(
                        ErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "Idempotency-Key was already used with a different import payload.");
            }
            return toPreview(job);
        }

        validateHierarchy(institutionId, course, academicYearId, semesterId, sectionId);

        ParseResult parsed = parser.parse(fileBytes, fileName, sheetName);
        List<RosterImportIssue> errors = new ArrayList<>(parsed.errors());
        List<RosterImportIssue> warnings = new ArrayList<>();

        List<String> usns = parsed.validRows().stream().map(RosterImportRow::usn).toList();
        Map<String, Student> existingByUsn = students.findByUsns(institutionId, usns).stream()
                .collect(Collectors.toMap(Student::usn, Function.identity()));
        Set<UUID> alreadyEnrolled = enrollments.findEnrolledStudentIds(
                courseId, academicYearId, semesterId);

        List<RosterImportRow> readyRows = new ArrayList<>();
        for (RosterImportRow row : parsed.validRows()) {
            Student existing = existingByUsn.get(row.usn());
            if (existing != null) {
                if (existing.status() != StudentStatus.ACTIVE) {
                    errors.add(new RosterImportIssue(
                            row.rowNumber(),
                            "USN",
                            "ROSTER_STUDENT_INACTIVE",
                            "Student '" + row.usn() + "' is " + existing.status() + " and cannot be enrolled."));
                    continue;
                }
                if (!existing.fullName().equalsIgnoreCase(row.fullName())) {
                    warnings.add(new RosterImportIssue(
                            row.rowNumber(),
                            "Full Name",
                            "ROSTER_NAME_MISMATCH",
                            "Name differs from existing student master record; existing identity will be kept."));
                }
                if (alreadyEnrolled.contains(existing.id())) {
                    warnings.add(new RosterImportIssue(
                            row.rowNumber(),
                            "USN",
                            "ROSTER_ALREADY_ENROLLED",
                            "Student '" + row.usn() + "' is already enrolled in this offering."));
                }
            }
            readyRows.add(row);
        }

        UUID jobId = UUID.randomUUID();
        StoredPayload payload = new StoredPayload(
                academicYearId, semesterId, sectionId, readyRows, warnings);
        StoredErrorSummary errorSummary = new StoredErrorSummary(errors, warnings);

        ImportJob job = new ImportJob(
                jobId,
                institutionId,
                courseId,
                null,
                actorId,
                ImportJobType.ROSTER,
                fileName == null ? "roster.xlsx" : fileName.strip(),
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
                Map.of(
                        "courseId", courseId,
                        "departmentId", course.departmentId(),
                        "totalRows", parsed.totalRows(),
                        "failedRows", errors.size(),
                        "warningRows", warnings.size()),
                "ROSTER_IMPORT_PREVIEW");

        return new RosterImportPreview(
                jobId,
                ImportJobStatus.PREVIEW,
                parsed.sheetName(),
                parsed.totalRows(),
                readyRows.size(),
                warnings.size(),
                errors.size(),
                errors,
                warnings);
    }

    @Transactional
    public RosterImportPreview confirmImport(UUID jobId) {
        if (jobId == null) {
            throw new ValidationException("jobId", "jobId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        ImportJob job = importJobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("ImportJob", jobId));

        if (job.importType() != ImportJobType.ROSTER || job.courseId() == null) {
            throw new ValidationException("jobId", "Import job is not a roster import.");
        }

        Course course = courses.findById(institutionId, job.courseId())
                .orElseThrow(() -> new NotFoundException("Course", job.courseId()));
        authorization.requireCourse(Permission.ROSTER_WRITE, course.id(), course.departmentId());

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

        List<String> usns = payload.rows().stream().map(RosterImportRow::usn).toList();
        Map<String, Student> existingByUsn = new LinkedHashMap<>(
                students.findByUsns(institutionId, usns).stream()
                        .collect(Collectors.toMap(Student::usn, Function.identity())));
        Set<UUID> alreadyEnrolled = new java.util.HashSet<>(enrollments.findEnrolledStudentIds(
                job.courseId(), payload.academicYearId(), payload.semesterId()));

        int successfulCount = 0;
        for (RosterImportRow row : payload.rows()) {
            Student student = existingByUsn.get(row.usn());
            if (student == null) {
                UUID newStudentId = UUID.randomUUID();
                student = new Student(
                        newStudentId,
                        institutionId,
                        course.departmentId(),
                        null,
                        row.usn(),
                        row.fullName(),
                        row.email(),
                        row.admissionYear(),
                        payload.semesterId(),
                        StudentStatus.ACTIVE,
                        null,
                        null);
                students.insert(student, actorId);
                existingByUsn.put(row.usn(), student);
            } else if (student.status() != StudentStatus.ACTIVE) {
                throw new PolicyException(
                        ErrorCode.VALIDATION_FAILED,
                        "Student '" + row.usn() + "' is not ACTIVE.");
            }

            if (!alreadyEnrolled.contains(student.id())) {
                enrollments.insert(
                        UUID.randomUUID(),
                        student.id(),
                        job.courseId(),
                        payload.academicYearId(),
                        payload.semesterId(),
                        payload.sectionId(),
                        null,
                        EnrollmentStatus.ACTIVE,
                        actorId);
                alreadyEnrolled.add(student.id());
            }
            successfulCount++;
        }

        Instant completedAt = clock.instant();
        if (completedAt.isBefore(startedAt)) {
            completedAt = startedAt;
        }
        importJobs.updateStatus(
                institutionId,
                jobId,
                ImportJobStatus.COMPLETED,
                successfulCount,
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
                Map.of("status", ImportJobStatus.PREVIEW.name()),
                Map.of(
                        "status", ImportJobStatus.COMPLETED.name(),
                        "courseId", job.courseId(),
                        "departmentId", course.departmentId(),
                        "successfulRows", successfulCount),
                "ROSTER_IMPORT_CONFIRMED");

        return new RosterImportPreview(
                jobId,
                ImportJobStatus.COMPLETED,
                job.sheetName(),
                job.totalRows(),
                successfulCount,
                job.warningRows(),
                0,
                List.of(),
                payload.warnings());
    }

    private void validateHierarchy(
            UUID institutionId,
            Course course,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId) {

        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("AcademicYear", academicYearId));
        Semester semester = semesters.findById(institutionId, semesterId)
                .orElseThrow(() -> new NotFoundException("Semester", semesterId));
        if (!academicYearId.equals(semester.academicYearId())) {
            throw new ValidationException(
                    "semesterId", "Semester does not belong to the specified academic year.");
        }
        if (sectionId != null) {
            Section section = sections.findById(institutionId, sectionId)
                    .orElseThrow(() -> new NotFoundException("Section", sectionId));
            if (!course.departmentId().equals(section.departmentId())
                    || !academicYearId.equals(section.academicYearId())
                    || !semesterId.equals(section.semesterId())) {
                throw new ValidationException(
                        "sectionId",
                        "Section does not match the course department, academic year, and semester.");
            }
        }
    }

    private RosterImportPreview toPreview(ImportJob job) {
        StoredErrorSummary summary = job.errorSummaryJson() == null
                ? new StoredErrorSummary(List.of(), List.of())
                : readJson(job.errorSummaryJson(), StoredErrorSummary.class);
        StoredPayload payload = job.sourceMetadataJson() == null
                ? new StoredPayload(null, null, null, List.of(), List.of())
                : readJson(job.sourceMetadataJson(), StoredPayload.class);
        int ready = job.status() == ImportJobStatus.COMPLETED
                ? job.successfulRows()
                : payload.rows().size();
        return new RosterImportPreview(
                job.id(),
                job.status(),
                job.sheetName(),
                job.totalRows(),
                ready,
                job.warningRows(),
                job.failedRows(),
                summary.errors(),
                summary.warnings());
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize import metadata", exception);
        }
    }

    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to parse stored import metadata", exception);
        }
    }
}
