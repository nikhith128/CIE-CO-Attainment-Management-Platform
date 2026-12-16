package com.cie.attainment.configuration;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [PROVISIONAL] Manages declarative {@link CourseAssessmentScheme} records so courses of any type
 * (THEORY, INTEGRATED, LAB_ONLY, or custom) configure their own CIE components and minimums.
 */
@Service
public class CourseAssessmentSchemeService {

    private static final Set<String> ALLOWED_KINDS = Set.of("AVERAGE", "COMPONENT", "SUM");

    private final CourseAssessmentSchemeRepository schemes;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public CourseAssessmentSchemeService(
            CourseAssessmentSchemeRepository schemes,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.schemes = schemes;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CourseAssessmentScheme> list(UUID courseId, String courseType) {
        UUID institutionId = authorization.currentInstitutionId();
        authorization.requireInstitution(Permission.CONFIG_READ);
        return schemes.findVisible(institutionId, courseId, courseType);
    }

    @Transactional(readOnly = true)
    public CourseAssessmentScheme get(UUID schemeId) {
        UUID institutionId = authorization.currentInstitutionId();
        authorization.requireInstitution(Permission.CONFIG_READ);
        CourseAssessmentScheme scheme = schemes.findById(schemeId)
                .orElseThrow(() -> new NotFoundException("Course assessment scheme not found."));
        if (scheme.institutionId() != null && !scheme.institutionId().equals(institutionId)) {
            throw new NotFoundException("Course assessment scheme not found.");
        }
        return scheme;
    }

    @Transactional
    public CourseAssessmentScheme create(
            UUID courseId,
            String courseType,
            String schemeName,
            BigDecimal maxTotalMarks,
            BigDecimal minTotalMarks,
            List<Map<String, Object>> components,
            boolean active) {

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        authorization.requireInstitution(Permission.CONFIG_MANAGE);

        String normalizedType = normalizeType(courseType);
        validatePayload(normalizedType, schemeName, maxTotalMarks, minTotalMarks, components);
        if (active && schemes.existsActiveConflict(institutionId, courseId, normalizedType, null)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "An active assessment scheme already exists for type " + normalizedType + ".");
        }

        Instant now = clock.instant();
        CourseAssessmentScheme created = new CourseAssessmentScheme(
                UUID.randomUUID(),
                institutionId,
                courseId,
                normalizedType,
                schemeName.trim(),
                maxTotalMarks,
                minTotalMarks,
                components,
                active,
                now,
                now);
        schemes.insert(created, actorId);
        audit.record(AuditAction.INSERT, "course_assessment_schemes", created.id(), null, toAuditMap(created), null);
        return created;
    }

    @Transactional
    public CourseAssessmentScheme update(
            UUID schemeId,
            String courseType,
            String schemeName,
            BigDecimal maxTotalMarks,
            BigDecimal minTotalMarks,
            List<Map<String, Object>> components,
            boolean active) {

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        authorization.requireInstitution(Permission.CONFIG_MANAGE);

        CourseAssessmentScheme existing = schemes.findById(schemeId)
                .orElseThrow(() -> new NotFoundException("Course assessment scheme not found."));
        if (existing.institutionId() == null) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "System default schemes are immutable; create an institution or course override instead.");
        }
        if (!existing.institutionId().equals(institutionId)) {
            throw new NotFoundException("Course assessment scheme not found.");
        }

        String normalizedType = normalizeType(courseType);
        validatePayload(normalizedType, schemeName, maxTotalMarks, minTotalMarks, components);
        if (active && schemes.existsActiveConflict(institutionId, existing.courseId(), normalizedType, schemeId)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Another active assessment scheme already exists for type " + normalizedType + ".");
        }

        CourseAssessmentScheme updated = new CourseAssessmentScheme(
                existing.id(),
                existing.institutionId(),
                existing.courseId(),
                normalizedType,
                schemeName.trim(),
                maxTotalMarks,
                minTotalMarks,
                components,
                active,
                existing.createdAt(),
                clock.instant());
        schemes.update(updated, actorId);
        audit.record(AuditAction.UPDATE, "course_assessment_schemes", updated.id(), toAuditMap(existing), toAuditMap(updated), null);
        return updated;
    }

    private static Map<String, Object> toAuditMap(CourseAssessmentScheme s) {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("id", s.id());
        map.put("institutionId", s.institutionId());
        map.put("courseId", s.courseId());
        map.put("courseType", s.courseType());
        map.put("schemeName", s.schemeName());
        map.put("maxTotalMarks", s.maxTotalMarks());
        map.put("minTotalMarks", s.minTotalMarks());
        map.put("active", s.active());
        map.put("componentCount", s.components().size());
        return map;
    }

    private String normalizeType(String courseType) {
        if (courseType == null || courseType.isBlank()) {
            throw new ValidationException("courseType", "Course type must not be blank.");
        }
        return courseType.trim().toUpperCase(Locale.ROOT);
    }

    private void validatePayload(
            String courseType,
            String schemeName,
            BigDecimal maxTotalMarks,
            BigDecimal minTotalMarks,
            List<Map<String, Object>> components) {
        if (schemeName == null || schemeName.isBlank()) {
            throw new ValidationException("schemeName", "Scheme name must not be blank.");
        }
        if (maxTotalMarks == null || maxTotalMarks.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("maxTotalMarks", "Max total marks must be positive.");
        }
        if (minTotalMarks != null && (minTotalMarks.compareTo(BigDecimal.ZERO) < 0
                || minTotalMarks.compareTo(maxTotalMarks) > 0)) {
            throw new ValidationException(
                    "minTotalMarks", "Minimum total marks must be between 0 and max total marks.");
        }
        if (components == null || components.isEmpty()) {
            throw new ValidationException("components", "At least one CIE component must be configured.");
        }
        for (int i = 0; i < components.size(); i++) {
            Map<String, Object> c = components.get(i);
            Object code = c.get("code");
            Object kind = c.get("kind");
            if (code == null || code.toString().isBlank()) {
                throw new ValidationException("components[" + i + "].code", "Component code is required.");
            }
            if (kind == null || !ALLOWED_KINDS.contains(kind.toString().trim().toUpperCase(Locale.ROOT))) {
                throw new ValidationException(
                        "components[" + i + "].kind", "Kind must be AVERAGE, COMPONENT, or SUM.");
            }
            boolean hasTypes = (c.get("assessmentType") != null && !c.get("assessmentType").toString().isBlank())
                    || (c.get("assessmentTypes") instanceof Collection<?> col && !col.isEmpty());
            if (!hasTypes) {
                throw new ValidationException(
                        "components[" + i + "].assessmentTypes", "At least one assessment type is required.");
            }
        }
    }
}
