package com.cie.attainment.excel;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.excel.UserExcelParser.ParseResult;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.jobs.ImportJobStatus;
import com.cie.attainment.jobs.ImportJobType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional bulk user import from Excel (FR-USER-006): preview/validate then atomic confirm.
 */
@Service
public class UserImportService {

    private static final String PAYLOAD_KIND = "USER_IMPORT";

    private record StoredPayload(String kind, List<UserImportRow> rows) {
    }

    private record StoredErrorSummary(List<RosterImportIssue> errors) {
    }

    private final UserExcelParser parser;
    private final ImportJobRepository importJobs;
    private final UserManagementRepository users;
    private final DepartmentRepository departments;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public UserImportService(
            UserExcelParser parser,
            ImportJobRepository importJobs,
            UserManagementRepository users,
            DepartmentRepository departments,
            AuthorizationService authorization,
            AuditService audit,
            ObjectMapper objectMapper,
            Clock clock) {
        this.parser = parser;
        this.importJobs = importJobs;
        this.users = users;
        this.departments = departments;
        this.authorization = authorization;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public RosterImportPreview previewImport(
            String sheetName,
            String idempotencyKey,
            String fileName,
            String contentType,
            byte[] fileBytes) {

        authorization.requireInstitution(Permission.USER_MANAGE);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ApiException(
                    ErrorCode.IDEMPOTENCY_KEY_REQUIRED,
                    "Idempotency-Key header is required for imports.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        String normalizedKey = idempotencyKey.strip();
        String fileHash = ExcelWorkbookSupport.sha256Hex(fileBytes);

        Optional<ImportJob> existingJob = importJobs.findByIdempotencyKey(institutionId, normalizedKey);
        if (existingJob.isPresent()) {
            ImportJob job = existingJob.get();
            if (!fileHash.equals(job.fileHash()) || job.importType() != ImportJobType.OTHER) {
                throw new ConflictException(
                        ErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "Idempotency-Key was already used with a different import payload.");
            }
            return toPreview(job);
        }

        ParseResult parsed = parser.parse(fileBytes, fileName, sheetName);
        Map<String, UUID> deptIdsByCode = departments.findAll(institutionId).stream()
                .collect(Collectors.toMap(Department::code, Department::id));

        List<RosterImportIssue> errors = new ArrayList<>(parsed.errors());
        List<UserImportRow> readyRows = new ArrayList<>();

        for (UserImportRow row : parsed.validRows()) {
            boolean rowValid = true;
            if (users.existsByEmail(institutionId, row.email())) {
                errors.add(new RosterImportIssue(
                        row.rowNumber(),
                        "Email",
                        "USER_DUPLICATE_EMAIL",
                        "A user with email '" + row.email() + "' already exists."));
                rowValid = false;
            }
            if (row.departmentCode() != null && !deptIdsByCode.containsKey(row.departmentCode())) {
                errors.add(new RosterImportIssue(
                        row.rowNumber(),
                        "Department Code",
                        "UNKNOWN_DEPARTMENT",
                        "Unknown department code '" + row.departmentCode() + "'."));
                rowValid = false;
            }
            if (row.role() != null && users.findRoleIdByCode(row.role()).isEmpty()) {
                errors.add(new RosterImportIssue(
                        row.rowNumber(),
                        "Role",
                        "UNKNOWN_ROLE",
                        "Role '" + row.role() + "' is not configured."));
                rowValid = false;
            }
            if (rowValid) {
                readyRows.add(row);
            }
        }

        UUID jobId = UUID.randomUUID();
        ImportJob job = new ImportJob(
                jobId,
                institutionId,
                null,
                null,
                actorId,
                ImportJobType.OTHER,
                fileName == null ? "users.xlsx" : fileName.strip(),
                contentType,
                fileBytes == null ? 0L : (long) fileBytes.length,
                fileHash,
                null,
                parsed.sheetName(),
                normalizedKey,
                ImportJobStatus.PREVIEW,
                parsed.totalRows(),
                0,
                0,
                errors.size(),
                writeJson(new StoredErrorSummary(errors)),
                writeJson(new StoredPayload(PAYLOAD_KIND, readyRows)),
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
                        "kind", PAYLOAD_KIND,
                        "totalRows", parsed.totalRows(),
                        "failedRows", errors.size()),
                "USER_IMPORT_PREVIEW");

        return new RosterImportPreview(
                jobId,
                ImportJobStatus.PREVIEW,
                parsed.sheetName(),
                parsed.totalRows(),
                readyRows.size(),
                0,
                errors.size(),
                errors,
                List.of());
    }

    @Transactional
    public RosterImportPreview confirmImport(UUID jobId) {
        authorization.requireInstitution(Permission.USER_MANAGE);
        if (jobId == null) {
            throw new ValidationException("jobId", "jobId is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        ImportJob job = importJobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("ImportJob", jobId));
        if (job.importType() != ImportJobType.OTHER || job.sourceMetadataJson() == null) {
            throw new ValidationException("jobId", "Import job is not a user import.");
        }
        StoredPayload payload = readJson(job.sourceMetadataJson(), StoredPayload.class);
        if (!PAYLOAD_KIND.equals(payload.kind())) {
            throw new ValidationException("jobId", "Import job is not a user import.");
        }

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

        Instant startedAt = clock.instant();
        Map<String, UUID> deptIdsByCode = departments.findAll(institutionId).stream()
                .collect(Collectors.toMap(Department::code, Department::id));

        int createdCount = 0;
        for (UserImportRow row : payload.rows()) {
            if (users.existsByEmail(institutionId, row.email())) {
                throw new ConflictException(
                        "A user with email '" + row.email() + "' already exists.");
            }
            UUID deptId = row.departmentCode() == null ? null : deptIdsByCode.get(row.departmentCode());
            if (row.departmentCode() != null && deptId == null) {
                throw new ValidationException(
                        "departmentCode", "Unknown department code '" + row.departmentCode() + "'.");
            }

            UUID userId = UUID.randomUUID();
            users.insert(
                    userId,
                    institutionId,
                    deptId,
                    row.fullName(),
                    row.email(),
                    null,
                    row.phone(),
                    UserStatus.ACTIVE,
                    actorId);

            if (row.role() != null) {
                UUID roleId = users.findRoleIdByCode(row.role())
                        .orElseThrow(() -> new ValidationException(
                                "role", "Role '" + row.role() + "' is not configured."));
                ScopeType scopeType = row.scopeType() == null ? ScopeType.GLOBAL : row.scopeType();
                UUID grantDeptId = scopeType == ScopeType.DEPARTMENT ? deptId : null;
                users.insertRoleGrant(
                        UUID.randomUUID(), userId, roleId, scopeType, grantDeptId, null, null, actorId);
            }
            createdCount++;
        }

        Instant completedAt = clock.instant();
        if (completedAt.isBefore(startedAt)) {
            completedAt = startedAt;
        }
        importJobs.updateStatus(
                institutionId,
                jobId,
                ImportJobStatus.COMPLETED,
                createdCount,
                0,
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
                        "kind", PAYLOAD_KIND,
                        "status", ImportJobStatus.COMPLETED.name(),
                        "successfulRows", createdCount),
                "USER_IMPORT_CONFIRMED");

        return new RosterImportPreview(
                jobId,
                ImportJobStatus.COMPLETED,
                job.sheetName(),
                job.totalRows(),
                createdCount,
                0,
                0,
                List.of(),
                List.of());
    }

    private RosterImportPreview toPreview(ImportJob job) {
        StoredErrorSummary summary = job.errorSummaryJson() == null
                ? new StoredErrorSummary(List.of())
                : readJson(job.errorSummaryJson(), StoredErrorSummary.class);
        StoredPayload payload = job.sourceMetadataJson() == null
                ? new StoredPayload(PAYLOAD_KIND, List.of())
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
                0,
                job.failedRows(),
                summary.errors(),
                List.of());
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize user import metadata", exception);
        }
    }

    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to parse stored user import metadata", exception);
        }
    }
}
