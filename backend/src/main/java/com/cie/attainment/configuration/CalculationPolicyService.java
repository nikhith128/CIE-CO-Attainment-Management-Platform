package com.cie.attainment.configuration;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiErrorDetail;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Versioned calculation-policy configuration lifecycle (list, create draft, edit draft, validate,
 * approve, retire).
 *
 * <p>No attainment formula runs here. Only configuration metadata, constraints, effective-date
 * non-overlap and approval freeze rules are enforced.</p>
 */
@Service
public class CalculationPolicyService {

    static final String ENTITY = "calculation_policy_versions";
    private static final int MAX_NAME_LENGTH = 120;

    public record PolicyDraftCommand(
            String versionName,
            BigDecimal formativeWeight,
            BigDecimal summativeWeight,
            BigDecimal directWeight,
            BigDecimal indirectWeight,
            BigDecimal targetStudentScorePct,
            BigDecimal thresholdLevel1,
            BigDecimal thresholdLevel2,
            BigDecimal thresholdLevel3,
            PolicyRoundingMode roundingMode,
            Integer roundingDecimals,
            MarkInclusionRule missingMarkRule,
            MarkInclusionRule absentMarkRule,
            MarkInclusionRule withheldMarkRule,
            MarkInclusionRule exemptMarkRule,
            Map<String, Object> summativeSource,
            PoPsoCombineRule poPsoCombineRule,
            CoAverageBlankRule coAverageBlankRule,
            Map<String, Object> parameters,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String notes) {
    }

    private final CalculationPolicyRepository policies;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public CalculationPolicyService(
            CalculationPolicyRepository policies,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.policies = policies;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<CalculationPolicyVersion> list(PolicyStatus status, Pageable pageable) {
        authorization.require(Permission.CONFIG_READ);
        return policies.findPage(authorization.currentInstitutionId(), status, pageable);
    }

    @Transactional(readOnly = true)
    public CalculationPolicyVersion get(UUID policyId) {
        authorization.require(Permission.CONFIG_READ);
        if (policyId == null) {
            throw new ValidationException("policyId", "policyId is required.");
        }
        return policies.findById(authorization.currentInstitutionId(), policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));
    }

    @Transactional
    public CalculationPolicyVersion createDraft(PolicyDraftCommand command) {
        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        String normalizedName = normalizeVersionName(command.versionName());
        int nextVersion = policies.maxVersionNo(institutionId) + 1;

        CalculationPolicyVersion draft = new CalculationPolicyVersion(
                UUID.randomUUID(),
                institutionId,
                nextVersion,
                normalizedName,
                PolicyStatus.DRAFT,
                command.formativeWeight(),
                command.summativeWeight(),
                command.directWeight(),
                command.indirectWeight(),
                command.targetStudentScorePct(),
                command.thresholdLevel1(),
                command.thresholdLevel2(),
                command.thresholdLevel3(),
                command.roundingMode(),
                command.roundingDecimals() == null ? -1 : command.roundingDecimals(),
                command.missingMarkRule(),
                command.absentMarkRule(),
                command.withheldMarkRule(),
                command.exemptMarkRule(),
                copyMap(command.summativeSource()),
                command.poPsoCombineRule(),
                command.coAverageBlankRule(),
                copyMap(command.parameters()),
                command.effectiveFrom(),
                command.effectiveTo(),
                null,
                null,
                normalizeNotes(command.notes()),
                null,
                null);

        CalculationPolicyValidator.requireValid(draft);

        try {
            policies.insertDraft(draft, actorId);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("Could not create calculation policy draft.");
        }

        CalculationPolicyVersion saved = policies.findById(institutionId, draft.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted policy draft could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public CalculationPolicyVersion updateDraft(UUID policyId, PolicyDraftCommand command) {
        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        if (policyId == null) {
            throw new ValidationException("policyId", "policyId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        CalculationPolicyVersion existing = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));
        if (existing.status() != PolicyStatus.DRAFT) {
            throw new PolicyException(
                    ErrorCode.POLICY_IN_USE,
                    "Only DRAFT calculation policy versions can be edited.");
        }
        if (!hasAnyDraftField(command)) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        CalculationPolicyVersion updated = new CalculationPolicyVersion(
                existing.id(),
                existing.institutionId(),
                existing.versionNo(),
                command.versionName() == null
                        ? existing.versionName()
                        : normalizeVersionName(command.versionName()),
                PolicyStatus.DRAFT,
                orExisting(command.formativeWeight(), existing.formativeWeight()),
                orExisting(command.summativeWeight(), existing.summativeWeight()),
                orExisting(command.directWeight(), existing.directWeight()),
                orExisting(command.indirectWeight(), existing.indirectWeight()),
                orExisting(command.targetStudentScorePct(), existing.targetStudentScorePct()),
                orExisting(command.thresholdLevel1(), existing.thresholdLevel1()),
                orExisting(command.thresholdLevel2(), existing.thresholdLevel2()),
                orExisting(command.thresholdLevel3(), existing.thresholdLevel3()),
                orExisting(command.roundingMode(), existing.roundingMode()),
                command.roundingDecimals() == null
                        ? existing.roundingDecimals()
                        : command.roundingDecimals(),
                orExisting(command.missingMarkRule(), existing.missingMarkRule()),
                orExisting(command.absentMarkRule(), existing.absentMarkRule()),
                orExisting(command.withheldMarkRule(), existing.withheldMarkRule()),
                orExisting(command.exemptMarkRule(), existing.exemptMarkRule()),
                command.summativeSource() == null
                        ? existing.summativeSource()
                        : copyMap(command.summativeSource()),
                orExisting(command.poPsoCombineRule(), existing.poPsoCombineRule()),
                orExisting(command.coAverageBlankRule(), existing.coAverageBlankRule()),
                command.parameters() == null
                        ? existing.parameters()
                        : copyMap(command.parameters()),
                orExisting(command.effectiveFrom(), existing.effectiveFrom()),
                command.effectiveTo() == null ? existing.effectiveTo() : command.effectiveTo(),
                null,
                null,
                command.notes() == null ? existing.notes() : normalizeNotes(command.notes()),
                existing.createdAt(),
                existing.updatedAt());

        CalculationPolicyValidator.requireValid(updated);

        policies.updateDraft(updated, actorId);

        CalculationPolicyVersion saved = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new IllegalStateException(
                        "An updated policy draft could not be read back"));
        audit.recordUpdate(ENTITY, saved.id(), snapshot(existing), snapshot(saved), null);
        return saved;
    }

    @Transactional(readOnly = true)
    public PolicyValidationResult validate(UUID policyId) {
        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        if (policyId == null) {
            throw new ValidationException("policyId", "policyId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        CalculationPolicyVersion policy = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));

        List<ApiErrorDetail> issues = new ArrayList<>(CalculationPolicyValidator.collectIssues(policy));
        List<UUID> overlapping = policy.effectiveFrom() == null
                ? List.of()
                : policies.findOverlappingApprovedIds(
                        institutionId, policy.id(), policy.effectiveFrom(), policy.effectiveTo());

        if (!overlapping.isEmpty()) {
            issues.add(new ApiErrorDetail(
                    "effectiveFrom",
                    ErrorCode.POLICY_ALREADY_ACTIVE.name(),
                    "Effective date range overlaps an existing approved policy version.",
                    overlapping));
        }

        return new PolicyValidationResult(issues.isEmpty(), List.copyOf(issues), overlapping);
    }

    @Transactional
    public CalculationPolicyVersion approve(UUID policyId) {
        authorization.requireInstitution(Permission.CONFIG_APPROVE);
        if (policyId == null) {
            throw new ValidationException("policyId", "policyId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        CalculationPolicyVersion existing = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));
        if (existing.status() == PolicyStatus.APPROVED) {
            throw new PolicyException(
                    ErrorCode.POLICY_ALREADY_ACTIVE,
                    "Calculation policy version is already approved.");
        }
        if (existing.status() != PolicyStatus.DRAFT) {
            throw new PolicyException(
                    ErrorCode.POLICY_IN_USE,
                    "Retired calculation policy versions cannot be approved.");
        }

        CalculationPolicyValidator.requireValid(existing);

        List<UUID> overlapping = policies.findOverlappingApprovedIds(
                institutionId, existing.id(), existing.effectiveFrom(), existing.effectiveTo());
        if (!overlapping.isEmpty()) {
            throw new PolicyException(
                    ErrorCode.POLICY_ALREADY_ACTIVE,
                    "Effective date range overlaps an existing approved policy version.");
        }

        Instant approvedAt = clock.instant();
        try {
            policies.approve(institutionId, policyId, actorId, approvedAt);
        } catch (DataIntegrityViolationException exception) {
            throw new PolicyException(
                    ErrorCode.POLICY_ALREADY_ACTIVE,
                    "Effective date range overlaps an existing approved policy version.");
        }

        CalculationPolicyVersion saved = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new IllegalStateException(
                        "An approved policy could not be read back"));
        audit.record(
                AuditAction.APPROVE,
                ENTITY,
                saved.id(),
                snapshot(existing),
                snapshot(saved),
                "Approved calculation policy version " + saved.versionNo());
        return saved;
    }

    @Transactional
    public CalculationPolicyVersion retire(UUID policyId, LocalDate effectiveTo, String notes) {
        authorization.requireInstitution(Permission.CONFIG_APPROVE);
        if (policyId == null) {
            throw new ValidationException("policyId", "policyId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        CalculationPolicyVersion existing = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));
        if (existing.status() != PolicyStatus.APPROVED) {
            throw new ConflictException("Only APPROVED calculation policy versions can be retired.");
        }
        if (effectiveTo != null && !effectiveTo.isAfter(existing.effectiveFrom())) {
            throw new ValidationException(
                    "effectiveTo", "effectiveTo must be after effectiveFrom.");
        }

        String normalizedNotes = notes == null ? null : normalizeNotes(notes);
        policies.retire(institutionId, policyId, effectiveTo, normalizedNotes, actorId);

        CalculationPolicyVersion saved = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new IllegalStateException(
                        "A retired policy could not be read back"));
        audit.recordUpdate(ENTITY, saved.id(), snapshot(existing), snapshot(saved), "RETIRE");
        return saved;
    }

    private static <T> T orExisting(T candidate, T existing) {
        return candidate != null ? candidate : existing;
    }

    private static boolean hasAnyDraftField(PolicyDraftCommand command) {
        return command.versionName() != null
                || command.formativeWeight() != null
                || command.summativeWeight() != null
                || command.directWeight() != null
                || command.indirectWeight() != null
                || command.targetStudentScorePct() != null
                || command.thresholdLevel1() != null
                || command.thresholdLevel2() != null
                || command.thresholdLevel3() != null
                || command.roundingMode() != null
                || command.roundingDecimals() != null
                || command.missingMarkRule() != null
                || command.absentMarkRule() != null
                || command.withheldMarkRule() != null
                || command.exemptMarkRule() != null
                || command.summativeSource() != null
                || command.poPsoCombineRule() != null
                || command.coAverageBlankRule() != null
                || command.parameters() != null
                || command.effectiveFrom() != null
                || command.effectiveTo() != null
                || command.notes() != null;
    }

    private static String normalizeVersionName(String versionName) {
        String normalized = TextNormalizer.required(versionName, "versionName");
        if (normalized.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(
                    "versionName",
                    "versionName must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return normalized;
    }

    private static String normalizeNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return null;
        }
        return notes.strip();
    }

    private static Map<String, Object> copyMap(Map<String, Object> source) {
        return source == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }

    private static Map<String, Object> snapshot(CalculationPolicyVersion policy) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", policy.id());
        values.put("institutionId", policy.institutionId());
        values.put("versionNo", policy.versionNo());
        values.put("versionName", policy.versionName());
        values.put("status", policy.status().name());
        values.put("formativeWeight", policy.formativeWeight());
        values.put("summativeWeight", policy.summativeWeight());
        values.put("directWeight", policy.directWeight());
        values.put("indirectWeight", policy.indirectWeight());
        values.put("targetStudentScorePct", policy.targetStudentScorePct());
        values.put("thresholdLevel1", policy.thresholdLevel1());
        values.put("thresholdLevel2", policy.thresholdLevel2());
        values.put("thresholdLevel3", policy.thresholdLevel3());
        values.put("roundingMode", policy.roundingMode().name());
        values.put("roundingDecimals", policy.roundingDecimals());
        values.put("missingMarkRule", policy.missingMarkRule().name());
        values.put("absentMarkRule", policy.absentMarkRule().name());
        values.put("withheldMarkRule", policy.withheldMarkRule().name());
        values.put("exemptMarkRule", policy.exemptMarkRule().name());
        values.put("poPsoCombineRule", policy.poPsoCombineRule().name());
        values.put("coAverageBlankRule", policy.coAverageBlankRule().name());
        values.put("effectiveFrom", policy.effectiveFrom());
        values.put("effectiveTo", policy.effectiveTo());
        values.put("approvedBy", policy.approvedBy());
        values.put("approvedAt", policy.approvedAt());
        return values;
    }
}
