package com.cie.attainment.course;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import com.cie.attainment.institution.DepartmentRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Department-scoped Programme Specific Outcome (PSO) definitions (FR-COURSE-006). */
@Service
public class ProgramSpecificOutcomeService {

    static final String ENTITY = "program_specific_outcomes";
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_STATEMENT_LENGTH = 2000;

    private final ProgramSpecificOutcomeRepository outcomes;
    private final DepartmentRepository departments;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public ProgramSpecificOutcomeService(
            ProgramSpecificOutcomeRepository outcomes,
            DepartmentRepository departments,
            AuthorizationService authorization,
            AuditService audit) {
        this.outcomes = outcomes;
        this.departments = departments;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<ProgramSpecificOutcome> list(UUID departmentId, Pageable pageable) {
        authorization.require(Permission.CONFIG_READ);
        UUID institutionId = authorization.currentInstitutionId();
        if (departmentId != null) {
            departments.findById(institutionId, departmentId)
                    .orElseThrow(() -> new NotFoundException("Department", departmentId));
        }
        return outcomes.findPage(institutionId, departmentId, pageable);
    }

    @Transactional
    public ProgramSpecificOutcome create(
            UUID departmentId, String code, String title, String statement) {

        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        if (departmentId == null) {
            throw new ValidationException("departmentId", "departmentId is required.");
        }
        departments.findById(institutionId, departmentId)
                .orElseThrow(() -> new NotFoundException("Department", departmentId));

        String normalizedCode = TextNormalizer.code(code, "code");
        String normalizedTitle = normalizeOptional(title, "title", MAX_TITLE_LENGTH);
        String normalizedStatement = normalizeOptional(statement, "statement", MAX_STATEMENT_LENGTH);

        if (outcomes.existsByCode(departmentId, normalizedCode)) {
            throw new ConflictException("Program specific outcome code already exists in this department.");
        }

        ProgramSpecificOutcome pso = new ProgramSpecificOutcome(
                UUID.randomUUID(),
                departmentId,
                normalizedCode,
                normalizedTitle,
                normalizedStatement,
                null,
                null);
        try {
            outcomes.insert(pso, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("Program specific outcome code already exists in this department.");
        }

        ProgramSpecificOutcome saved = outcomes.findById(institutionId, pso.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Inserted program specific outcome could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public ProgramSpecificOutcome update(UUID psoId, String title, String statement) {
        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        if (psoId == null) {
            throw new ValidationException("psoId", "psoId is required.");
        }
        if (title == null && statement == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        ProgramSpecificOutcome existing = outcomes.findById(institutionId, psoId)
                .orElseThrow(() -> new NotFoundException("ProgramSpecificOutcome", psoId));

        String updatedTitle = title == null
                ? existing.title()
                : normalizeOptional(title, "title", MAX_TITLE_LENGTH);
        String updatedStatement = statement == null
                ? existing.statement()
                : normalizeOptional(statement, "statement", MAX_STATEMENT_LENGTH);

        ProgramSpecificOutcome updated = new ProgramSpecificOutcome(
                existing.id(),
                existing.departmentId(),
                existing.code(),
                updatedTitle,
                updatedStatement,
                existing.createdAt(),
                existing.updatedAt());
        outcomes.update(updated, actorId);

        ProgramSpecificOutcome saved = outcomes.findById(institutionId, psoId)
                .orElseThrow(() -> new IllegalStateException(
                        "Updated program specific outcome could not be read back"));
        audit.recordUpdate(ENTITY, saved.id(), snapshot(existing), snapshot(saved), null);
        return saved;
    }

    private static String normalizeOptional(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(
                    field, field + " must be at most " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static Map<String, Object> snapshot(ProgramSpecificOutcome pso) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", pso.id());
        values.put("departmentId", pso.departmentId());
        values.put("code", pso.code());
        values.put("title", pso.title());
        values.put("statement", pso.statement());
        return values;
    }
}
