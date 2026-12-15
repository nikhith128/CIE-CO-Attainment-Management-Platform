package com.cie.attainment.assessment;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Service for reusable versioned {@code assessment_config} templates. */
@Service
public class AssessmentTemplateService {

    public record CreateTemplateCommand(
            UUID courseId,
            String configName,
            String assessmentType,
            AssessmentCategory assessmentCategory,
            BigDecimal maxMarks,
            BigDecimal weightage,
            JsonNode structure,
            LocalDate effectiveFrom) {
    }

    private final AssessmentTemplateRepository templates;
    private final CourseRepository courses;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssessmentTemplateService(
            AssessmentTemplateRepository templates,
            CourseRepository courses,
            AuthorizationService authorization,
            AuditService audit,
            ObjectMapper objectMapper,
            Clock clock) {
        this.templates = templates;
        this.courses = courses;
        this.authorization = authorization;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<AssessmentTemplate> list(UUID courseId, String assessmentType, Pageable pageable) {
        authorization.require(Permission.CONFIG_READ);
        UUID institutionId = authorization.currentInstitutionId();
        if (courseId != null) {
            Course course = courses.findById(institutionId, courseId)
                    .orElseThrow(() -> new NotFoundException("Course", courseId));
            authorization.requireCourse(
                    Permission.ASSESSMENT_READ, course.id(), course.departmentId());
        }
        return templates.findVisible(institutionId, courseId, assessmentType, pageable);
    }

    @Transactional
    public AssessmentTemplate create(CreateTemplateCommand command) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        if (command.courseId() != null) {
            Course course = courses.findById(institutionId, command.courseId())
                    .orElseThrow(() -> new NotFoundException("Course", command.courseId()));
            authorization.requireCourse(
                    Permission.ASSESSMENT_MANAGE, course.id(), course.departmentId());
        } else {
            authorization.requireInstitution(Permission.CONFIG_MANAGE);
        }

        if (command.maxMarks() == null || command.maxMarks().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("maxMarks", "Template maxMarks must be greater than zero.");
        }
        if (command.weightage() != null
                && (command.weightage().compareTo(BigDecimal.ZERO) < 0
                        || command.weightage().compareTo(new BigDecimal("100")) > 0)) {
            throw new ValidationException("weightage", "weightage must be between 0 and 100.");
        }

        JsonNode structureNode = command.structure() == null
                ? objectMapper.createObjectNode()
                : command.structure();
        if (!structureNode.isObject()) {
            throw new ValidationException("structure", "Template structure must be a JSON object.");
        }

        String configName = command.configName().strip();
        String assessmentType = command.assessmentType().strip();
        AssessmentCategory category = command.assessmentCategory() == null
                ? AssessmentCategory.FORMATIVE
                : command.assessmentCategory();
        LocalDate effectiveFrom = command.effectiveFrom() == null
                ? LocalDate.now(clock)
                : command.effectiveFrom();

        Instant now = Instant.now(clock);
        Optional<AssessmentTemplate> previous =
                templates.findActiveByName(institutionId, command.courseId(), configName);
        previous.ifPresent(prev -> templates.closePreviousVersion(prev.id(), now, actorId));

        int versionNo = templates.nextVersionNo(institutionId, command.courseId(), configName);
        UUID id = UUID.randomUUID();
        AssessmentTemplate created = new AssessmentTemplate(
                id,
                institutionId,
                command.courseId(),
                configName,
                assessmentType,
                category,
                versionNo,
                command.maxMarks(),
                command.weightage(),
                structureNode.toString(),
                effectiveFrom,
                null,
                now,
                now);
        templates.insert(created, actorId);

        audit.record(
                AuditAction.INSERT,
                "assessment_config",
                id,
                previous.<Map<String, Object>>map(p -> Map.<String, Object>of(
                        "supersededId", p.id(),
                        "versionNo", p.versionNo())).orElse(null),
                Map.<String, Object>of(
                        "configName", configName,
                        "assessmentType", assessmentType,
                        "versionNo", versionNo,
                        "maxMarks", command.maxMarks()),
                "ASSESSMENT_TEMPLATE_CREATED");

        return created;
    }
}
