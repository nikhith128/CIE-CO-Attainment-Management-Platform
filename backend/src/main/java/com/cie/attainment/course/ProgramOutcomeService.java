package com.cie.attainment.course;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Institution-level Programme Outcome (PO) definitions (FR-COURSE-005). */
@Service
public class ProgramOutcomeService {

    static final String ENTITY = "program_outcomes";
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_STATEMENT_LENGTH = 2000;

    private final ProgramOutcomeRepository outcomes;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public ProgramOutcomeService(
            ProgramOutcomeRepository outcomes,
            AuthorizationService authorization,
            AuditService audit) {
        this.outcomes = outcomes;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<ProgramOutcome> list(Pageable pageable) {
        authorization.require(Permission.CONFIG_READ);
        return outcomes.findPage(authorization.currentInstitutionId(), pageable);
    }

    @Transactional
    public ProgramOutcome create(String code, String title, String statement) {
        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        String normalizedCode = TextNormalizer.code(code, "code");
        String normalizedTitle = normalizeOptional(title, "title", MAX_TITLE_LENGTH);
        String normalizedStatement = normalizeOptional(statement, "statement", MAX_STATEMENT_LENGTH);

        if (outcomes.existsByCode(institutionId, normalizedCode)) {
            throw new ConflictException("Program outcome code already exists.");
        }

        ProgramOutcome po = new ProgramOutcome(
                UUID.randomUUID(),
                institutionId,
                normalizedCode,
                normalizedTitle,
                normalizedStatement,
                null,
                null);
        try {
            outcomes.insert(po, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("Program outcome code already exists.");
        }

        ProgramOutcome saved = outcomes.findById(institutionId, po.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Inserted program outcome could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public ProgramOutcome update(UUID poId, String title, String statement) {
        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        if (poId == null) {
            throw new ValidationException("poId", "poId is required.");
        }
        if (title == null && statement == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        ProgramOutcome existing = outcomes.findById(institutionId, poId)
                .orElseThrow(() -> new NotFoundException("ProgramOutcome", poId));

        String updatedTitle = title == null
                ? existing.title()
                : normalizeOptional(title, "title", MAX_TITLE_LENGTH);
        String updatedStatement = statement == null
                ? existing.statement()
                : normalizeOptional(statement, "statement", MAX_STATEMENT_LENGTH);

        ProgramOutcome updated = new ProgramOutcome(
                existing.id(),
                existing.institutionId(),
                existing.code(),
                updatedTitle,
                updatedStatement,
                existing.createdAt(),
                existing.updatedAt());
        outcomes.update(updated, actorId);

        ProgramOutcome saved = outcomes.findById(institutionId, poId)
                .orElseThrow(() -> new IllegalStateException(
                        "Updated program outcome could not be read back"));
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

    private static Map<String, Object> snapshot(ProgramOutcome po) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", po.id());
        values.put("institutionId", po.institutionId());
        values.put("code", po.code());
        values.put("title", po.title());
        values.put("statement", po.statement());
        return values;
    }
}
