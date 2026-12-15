package com.cie.attainment.institution;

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

/** Institution profile setup and maintenance (FR-INST-001). */
@Service
public class InstitutionService {

    static final String ENTITY = "institutions";
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_ADDRESS_LENGTH = 500;

    private final InstitutionRepository institutions;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public InstitutionService(
            InstitutionRepository institutions,
            AuthorizationService authorization,
            AuditService audit) {
        this.institutions = institutions;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Institution> list(Pageable pageable) {
        authorization.require(Permission.INSTITUTION_READ);
        return institutions.findPageById(authorization.currentInstitutionId(), pageable);
    }

    @Transactional(readOnly = true)
    public Institution get(UUID institutionId) {
        authorization.require(Permission.INSTITUTION_READ);
        if (institutionId == null) {
            throw new ValidationException("institutionId", "institutionId is required.");
        }
        UUID callerInstitution = authorization.currentInstitutionId();
        if (!callerInstitution.equals(institutionId)) {
            throw new NotFoundException("Institution", institutionId);
        }
        return institutions.findById(institutionId)
                .orElseThrow(() -> new NotFoundException("Institution", institutionId));
    }

    @Transactional
    public Institution create(String name, String code, String address) {
        authorization.requireInstitution(Permission.INSTITUTION_MANAGE);
        UUID actorId = authorization.currentUserId();

        String normalizedName = normalizeName(name);
        String normalizedCode = TextNormalizer.code(code, "code");
        String normalizedAddress = normalizeOptionalAddress(address);

        if (institutions.existsByCode(normalizedCode)) {
            throw new ConflictException("Institution code already exists.");
        }

        Institution institution = new Institution(
                UUID.randomUUID(), normalizedName, normalizedCode, normalizedAddress, null, null);
        try {
            institutions.insert(institution, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("Institution code already exists.");
        }
        institutions.seedDefaults(institution.id());

        Institution saved = institutions.findById(institution.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Inserted institution could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public Institution update(UUID institutionId, String name, String address) {
        authorization.requireInstitution(Permission.INSTITUTION_MANAGE);
        if (institutionId == null) {
            throw new ValidationException("institutionId", "institutionId is required.");
        }
        if (name == null && address == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        UUID callerInstitution = authorization.currentInstitutionId();
        if (!callerInstitution.equals(institutionId)) {
            throw new NotFoundException("Institution", institutionId);
        }
        UUID actorId = authorization.currentUserId();

        Institution existing = institutions.findById(institutionId)
                .orElseThrow(() -> new NotFoundException("Institution", institutionId));

        String updatedName = name == null ? existing.name() : normalizeName(name);
        String updatedAddress = address == null ? existing.address() : normalizeOptionalAddress(address);

        Institution updated = new Institution(
                existing.id(),
                updatedName,
                existing.code(),
                updatedAddress,
                existing.createdAt(),
                existing.updatedAt());
        institutions.update(updated, actorId);

        Institution saved = institutions.findById(institutionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Updated institution could not be read back"));
        audit.recordUpdate(ENTITY, saved.id(), snapshot(existing), snapshot(saved), null);
        return saved;
    }

    private static String normalizeName(String name) {
        String normalized = TextNormalizer.required(name, "name");
        if (normalized.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(
                    "name", "name must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return normalized;
    }

    private static String normalizeOptionalAddress(String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        String trimmed = address.strip();
        if (trimmed.length() > MAX_ADDRESS_LENGTH) {
            throw new ValidationException(
                    "address", "address must be at most " + MAX_ADDRESS_LENGTH + " characters.");
        }
        return trimmed;
    }

    private static Map<String, Object> snapshot(Institution institution) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", institution.id());
        values.put("name", institution.name());
        values.put("code", institution.code());
        values.put("address", institution.address());
        return values;
    }
}
