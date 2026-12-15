package com.cie.attainment.assessment;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course assessment, choice-group, question, CO-mapping, and lifecycle management
 * ({@code FR-ASSESS-001..011}).
 */
@Service
public class AssessmentService {

    public record CreateAssessmentCommand(
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            UUID configId,
            UUID parentAssessmentId,
            String assessmentType,
            AssessmentCategory assessmentCategory,
            String assessmentName,
            String componentLabel,
            LocalDate assessmentDate,
            BigDecimal maxMarks,
            BigDecimal weightage,
            JsonNode choiceRule) {
    }

    public record UpdateAssessmentCommand(
            UUID sectionId,
            UUID parentAssessmentId,
            String assessmentType,
            AssessmentCategory assessmentCategory,
            String assessmentName,
            String componentLabel,
            LocalDate assessmentDate,
            BigDecimal maxMarks,
            BigDecimal weightage,
            JsonNode choiceRule) {
    }

    public record ChoiceGroupCommand(
            UUID id,
            int groupNo,
            String groupName,
            SelectionRule selectionRule,
            Integer pickCount,
            JsonNode ruleDefinition,
            String instructions) {
    }

    public record QuestionCommand(
            UUID choiceGroupId,
            String optionKey,
            int sequenceNo,
            String questionLabel,
            Integer mainQuestionNo,
            String subLabel,
            String questionText,
            BigDecimal maxMarks) {
    }

    public record QuestionCoMappingCommand(
            UUID questionId,
            UUID courseOutcomeId,
            BigDecimal mappingWeight,
            String changeReason) {
    }

    public record AssessmentDetail(
            Assessment assessment,
            List<QuestionChoiceGroup> choiceGroups,
            List<AssessmentQuestion> questions,
            List<QuestionCoMapping> coMappings,
            CoMappingCoverage coverage) {
    }

    public record CoMappingCoverage(
            int mappedQuestionCount,
            int totalQuestionCount,
            List<String> unmappedQuestionLabels,
            Map<String, BigDecimal> coMaxMarks) {
    }

    public record CoMappingSaveResult(
            UUID assessmentId,
            List<QuestionCoMapping> mappings,
            CoMappingCoverage coverage,
            boolean calculationStale) {
    }

    private final AssessmentRepository assessments;
    private final AssessmentTemplateRepository templates;
    private final QuestionChoiceGroupRepository choiceGroups;
    private final AssessmentQuestionRepository questions;
    private final QuestionCoMappingRepository questionCoMappings;
    private final CourseRepository courses;
    private final CourseOutcomeRepository courseOutcomes;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final SectionRepository sections;
    private final CalculationStalenessRepository staleness;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssessmentService(
            AssessmentRepository assessments,
            AssessmentTemplateRepository templates,
            QuestionChoiceGroupRepository choiceGroups,
            AssessmentQuestionRepository questions,
            QuestionCoMappingRepository questionCoMappings,
            CourseRepository courses,
            CourseOutcomeRepository courseOutcomes,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            SectionRepository sections,
            CalculationStalenessRepository staleness,
            AuthorizationService authorization,
            AuditService audit,
            ObjectMapper objectMapper,
            Clock clock) {
        this.assessments = assessments;
        this.templates = templates;
        this.choiceGroups = choiceGroups;
        this.questions = questions;
        this.questionCoMappings = questionCoMappings;
        this.courses = courses;
        this.courseOutcomes = courseOutcomes;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.sections = sections;
        this.staleness = staleness;
        this.authorization = authorization;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<Assessment> listByCourse(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            AssessmentStatus status,
            Pageable pageable) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = findCourseOrThrow(institutionId, courseId);
        authorization.requireCourse(Permission.ASSESSMENT_READ, course.id(), course.departmentId());
        return assessments.findByCourse(
                institutionId, courseId, academicYearId, semesterId, sectionId, status, pageable);
    }

    @Transactional(readOnly = true)
    public AssessmentDetail getDetail(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Assessment assessment = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_READ, assessment.courseId(), assessment.departmentId());
        List<QuestionChoiceGroup> groups = choiceGroups.findByAssessmentId(assessmentId);
        List<AssessmentQuestion> questionList = questions.findByAssessmentId(assessmentId);
        List<QuestionCoMapping> mappings = questionCoMappings.findActiveByAssessmentId(assessmentId);
        return new AssessmentDetail(
                assessment,
                groups,
                questionList,
                mappings,
                computeCoverage(questionList, mappings));
    }

    @Transactional
    public AssessmentDetail create(UUID courseId, CreateAssessmentCommand command) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Course course = findCourseOrThrow(institutionId, courseId);
        authorization.requireCourse(Permission.ASSESSMENT_MANAGE, course.id(), course.departmentId());

        validateOfferingHierarchy(
                institutionId,
                course,
                command.academicYearId(),
                command.semesterId(),
                command.sectionId());

        AssessmentTemplate template = null;
        if (command.configId() != null) {
            template = templates.findVisibleById(institutionId, command.configId())
                    .orElseThrow(() -> new NotFoundException("AssessmentTemplate", command.configId()));
            if (template.courseId() != null && !template.courseId().equals(courseId)) {
                throw new ValidationException(
                        "configId", "Template belongs to a different course.");
            }
        }

        String assessmentType = command.assessmentType() != null && !command.assessmentType().isBlank()
                ? command.assessmentType().strip()
                : (template != null ? template.assessmentType() : null);
        if (assessmentType == null || assessmentType.isBlank()) {
            throw new ValidationException("assessmentType", "assessmentType is required.");
        }

        AssessmentCategory category = command.assessmentCategory() != null
                ? command.assessmentCategory()
                : (template != null ? template.assessmentCategory() : AssessmentCategory.FORMATIVE);

        BigDecimal maxMarks = command.maxMarks() != null
                ? command.maxMarks()
                : (template != null ? template.maxMarks() : null);
        if (maxMarks == null || maxMarks.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("maxMarks", "maxMarks must be greater than zero.");
        }

        BigDecimal weightage = command.weightage() != null
                ? command.weightage()
                : (template != null ? template.weightage() : null);
        validateWeightage(weightage);

        String assessmentName = command.assessmentName().strip();
        if (assessments.existsDuplicateName(
                courseId,
                command.academicYearId(),
                command.semesterId(),
                command.sectionId(),
                assessmentName,
                null)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "An assessment with this name already exists for the offering.");
        }

        validateParentAssessment(institutionId, courseId, null, command.parentAssessmentId());

        String choiceRuleJson = normalizeJsonObject(command.choiceRule(), "choiceRule");
        UUID id = UUID.randomUUID();
        Instant now = Instant.now(clock);

        Assessment created = new Assessment(
                id,
                courseId,
                course.departmentId(),
                command.academicYearId(),
                command.semesterId(),
                command.sectionId(),
                command.configId(),
                command.parentAssessmentId(),
                assessmentType,
                category,
                assessmentName,
                blankToNull(command.componentLabel()),
                command.assessmentDate(),
                AssessmentStatus.DRAFT,
                maxMarks,
                weightage,
                choiceRuleJson,
                null,
                null,
                now,
                now);
        assessments.insert(created, actorId);

        List<QuestionChoiceGroup> createdGroups = new ArrayList<>();
        List<AssessmentQuestion> createdQuestions = new ArrayList<>();
        if (template != null) {
            instantiateFromTemplate(template, id, actorId, now, createdGroups, createdQuestions);
        }

        audit.record(
                AuditAction.INSERT,
                "assessments",
                id,
                null,
                Map.<String, Object>of(
                        "courseId", courseId,
                        "departmentId", course.departmentId(),
                        "assessmentName", assessmentName,
                        "assessmentType", assessmentType,
                        "configId", command.configId() == null ? "none" : command.configId()),
                "ASSESSMENT_CREATED");

        return new AssessmentDetail(
                created,
                createdGroups,
                createdQuestions,
                List.of(),
                computeCoverage(createdQuestions, List.of()));
    }

    @Transactional
    public Assessment update(UUID assessmentId, UpdateAssessmentCommand command) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, existing.courseId(), existing.departmentId());
        ensureMutable(existing);

        Course course = findCourseOrThrow(institutionId, existing.courseId());
        if (command.sectionId() != null) {
            validateOfferingHierarchy(
                    institutionId,
                    course,
                    existing.academicYearId(),
                    existing.semesterId(),
                    command.sectionId());
        }
        validateParentAssessment(
                institutionId, existing.courseId(), existing.id(), command.parentAssessmentId());

        if (command.maxMarks() == null || command.maxMarks().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("maxMarks", "maxMarks must be greater than zero.");
        }
        validateWeightage(command.weightage());

        String name = command.assessmentName().strip();
        if (assessments.existsDuplicateName(
                existing.courseId(),
                existing.academicYearId(),
                existing.semesterId(),
                command.sectionId(),
                name,
                assessmentId)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "An assessment with this name already exists for the offering.");
        }

        Assessment updated = new Assessment(
                existing.id(),
                existing.courseId(),
                existing.departmentId(),
                existing.academicYearId(),
                existing.semesterId(),
                command.sectionId(),
                existing.configId(),
                command.parentAssessmentId(),
                command.assessmentType().strip(),
                command.assessmentCategory(),
                name,
                blankToNull(command.componentLabel()),
                command.assessmentDate(),
                existing.status(),
                command.maxMarks(),
                command.weightage(),
                normalizeJsonObject(command.choiceRule(), "choiceRule"),
                existing.lockedAt(),
                existing.publishedAt(),
                existing.createdAt(),
                Instant.now(clock));
        assessments.update(updated, actorId);
        staleness.markCourseRunsStale(existing.courseId(), actorId);

        audit.recordUpdate(
                "assessments",
                assessmentId,
                Map.of("assessmentName", existing.assessmentName(), "maxMarks", existing.maxMarks()),
                Map.of("assessmentName", updated.assessmentName(), "maxMarks", updated.maxMarks()),
                "ASSESSMENT_UPDATED");

        return updated;
    }

    @Transactional
    public void deleteDraft(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, existing.courseId(), existing.departmentId());

        if (existing.status() != AssessmentStatus.DRAFT) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE,
                    "Only DRAFT assessments can be deleted.");
        }
        if (assessments.hasMarks(assessmentId)) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE,
                    "Assessments with recorded marks cannot be deleted.");
        }

        assessments.softDelete(assessmentId, actorId);
        audit.recordSoftDelete(
                "assessments",
                assessmentId,
                Map.of("courseId", existing.courseId(), "assessmentName", existing.assessmentName()),
                "ASSESSMENT_DELETED");
    }

    @Transactional(readOnly = true)
    public List<QuestionChoiceGroup> listChoiceGroups(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_READ, existing.courseId(), existing.departmentId());
        return choiceGroups.findByAssessmentId(assessmentId);
    }

    @Transactional
    public List<QuestionChoiceGroup> saveChoiceGroups(
            UUID assessmentId, List<ChoiceGroupCommand> commands) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, existing.courseId(), existing.departmentId());
        ensureMutable(existing);

        Set<Integer> seenGroupNos = new HashSet<>();
        for (ChoiceGroupCommand cmd : commands) {
            if (cmd.groupNo() <= 0) {
                throw new ValidationException("groupNo", "groupNo must be positive.");
            }
            if (!seenGroupNos.add(cmd.groupNo())) {
                throw new ValidationException(
                        "groupNo", "Duplicate groupNo " + cmd.groupNo() + " in request.");
            }
            validateChoiceGroupRule(cmd.selectionRule(), cmd.pickCount());
        }

        Map<UUID, QuestionChoiceGroup> currentById = choiceGroups.findByAssessmentId(assessmentId)
                .stream()
                .collect(Collectors.toMap(QuestionChoiceGroup::id, Function.identity()));

        Set<UUID> retainedIds = new HashSet<>();
        Instant now = Instant.now(clock);
        List<QuestionChoiceGroup> result = new ArrayList<>();

        for (ChoiceGroupCommand cmd : commands) {
            String ruleDef = normalizeJsonObject(cmd.ruleDefinition(), "ruleDefinition");
            if (cmd.id() != null && currentById.containsKey(cmd.id())) {
                retainedIds.add(cmd.id());
                QuestionChoiceGroup updated = new QuestionChoiceGroup(
                        cmd.id(),
                        assessmentId,
                        cmd.groupNo(),
                        cmd.groupName().strip(),
                        cmd.selectionRule(),
                        cmd.pickCount(),
                        ruleDef,
                        blankToNull(cmd.instructions()),
                        currentById.get(cmd.id()).createdAt(),
                        now);
                choiceGroups.update(updated, actorId);
                result.add(updated);
            } else {
                UUID id = UUID.randomUUID();
                retainedIds.add(id);
                QuestionChoiceGroup created = new QuestionChoiceGroup(
                        id,
                        assessmentId,
                        cmd.groupNo(),
                        cmd.groupName().strip(),
                        cmd.selectionRule(),
                        cmd.pickCount(),
                        ruleDef,
                        blankToNull(cmd.instructions()),
                        now,
                        now);
                choiceGroups.insert(created, actorId);
                result.add(created);
            }
        }

        for (QuestionChoiceGroup oldGroup : currentById.values()) {
            if (!retainedIds.contains(oldGroup.id())) {
                if (choiceGroups.isReferencedByActiveQuestion(assessmentId, oldGroup.id())) {
                    throw new ConflictException(
                            ErrorCode.CONFLICT,
                            "Choice group '" + oldGroup.groupName()
                                    + "' is still referenced by questions.");
                }
                choiceGroups.softDelete(oldGroup.id(), assessmentId, actorId);
            }
        }

        staleness.markCourseRunsStale(existing.courseId(), actorId);
        audit.recordUpdate(
                "question_choice_groups",
                assessmentId,
                Map.of("count", currentById.size()),
                Map.of("count", result.size()),
                "CHOICE_GROUPS_SAVED");

        return result;
    }

    @Transactional(readOnly = true)
    public List<AssessmentQuestion> listQuestions(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_READ, existing.courseId(), existing.departmentId());
        return questions.findByAssessmentId(assessmentId);
    }

    @Transactional
    public AssessmentQuestion addQuestion(UUID assessmentId, QuestionCommand command) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, existing.courseId(), existing.departmentId());
        ensureMutable(existing);

        validateQuestionCommand(assessmentId, null, command);

        Instant now = Instant.now(clock);
        UUID id = UUID.randomUUID();
        String label = command.questionLabel().strip();
        AssessmentQuestion created = new AssessmentQuestion(
                id,
                assessmentId,
                command.choiceGroupId(),
                command.choiceGroupId() == null ? null : blankToNull(command.optionKey()),
                command.sequenceNo(),
                label,
                command.mainQuestionNo() != null ? command.mainQuestionNo() : extractMainNo(label),
                command.subLabel() != null ? blankToNull(command.subLabel()) : extractSubLabel(label),
                blankToNull(command.questionText()),
                command.maxMarks(),
                now,
                now);
        questions.insert(created, actorId);
        staleness.markCourseRunsStale(existing.courseId(), actorId);

        audit.record(
                AuditAction.INSERT,
                "assessment_questions",
                id,
                null,
                Map.<String, Object>of(
                        "assessmentId", assessmentId,
                        "questionLabel", label,
                        "maxMarks", command.maxMarks()),
                "QUESTION_ADDED");

        return created;
    }

    @Transactional
    public AssessmentQuestion updateQuestion(
            UUID assessmentId, UUID questionId, QuestionCommand command) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment assessment = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, assessment.courseId(), assessment.departmentId());
        ensureMutable(assessment);

        AssessmentQuestion existing = questions.findByIdAndAssessmentId(questionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("AssessmentQuestion", questionId));

        if (existing.maxMarks().compareTo(command.maxMarks()) != 0
                && questions.hasMarks(assessmentId, questionId)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Question already has recorded marks; maxMarks cannot be altered.");
        }

        validateQuestionCommand(assessmentId, questionId, command);

        String label = command.questionLabel().strip();
        AssessmentQuestion updated = new AssessmentQuestion(
                existing.id(),
                assessmentId,
                command.choiceGroupId(),
                command.choiceGroupId() == null ? null : blankToNull(command.optionKey()),
                command.sequenceNo(),
                label,
                command.mainQuestionNo() != null ? command.mainQuestionNo() : extractMainNo(label),
                command.subLabel() != null ? blankToNull(command.subLabel()) : extractSubLabel(label),
                blankToNull(command.questionText()),
                command.maxMarks(),
                existing.createdAt(),
                Instant.now(clock));
        questions.update(updated, actorId);
        staleness.markCourseRunsStale(assessment.courseId(), actorId);

        audit.recordUpdate(
                "assessment_questions",
                questionId,
                Map.of("questionLabel", existing.questionLabel(), "maxMarks", existing.maxMarks()),
                Map.of("questionLabel", updated.questionLabel(), "maxMarks", updated.maxMarks()),
                "QUESTION_UPDATED");

        return updated;
    }

    @Transactional
    public void deleteQuestion(UUID assessmentId, UUID questionId) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment assessment = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, assessment.courseId(), assessment.departmentId());
        ensureMutable(assessment);

        AssessmentQuestion existing = questions.findByIdAndAssessmentId(questionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("AssessmentQuestion", questionId));
        if (questions.hasMarks(assessmentId, questionId)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Question already has recorded marks and cannot be deleted.");
        }

        Instant now = Instant.now(clock);
        for (QuestionCoMapping active : questionCoMappings.findActiveByQuestionId(questionId)) {
            questionCoMappings.closeMapping(active.id(), now, actorId);
        }
        questions.softDelete(questionId, assessmentId, actorId);
        staleness.markCourseRunsStale(assessment.courseId(), actorId);

        audit.recordSoftDelete(
                "assessment_questions",
                questionId,
                Map.of("assessmentId", assessmentId, "questionLabel", existing.questionLabel()),
                "QUESTION_DELETED");
    }

    @Transactional(readOnly = true)
    public CoMappingSaveResult getCoMappings(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Assessment assessment = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_READ, assessment.courseId(), assessment.departmentId());
        List<AssessmentQuestion> questionList = questions.findByAssessmentId(assessmentId);
        List<QuestionCoMapping> active = questionCoMappings.findActiveByAssessmentId(assessmentId);
        return new CoMappingSaveResult(
                assessmentId, active, computeCoverage(questionList, active), false);
    }

    @Transactional
    public CoMappingSaveResult saveCoMappings(
            UUID assessmentId, List<QuestionCoMappingCommand> commands) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment assessment = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_MANAGE, assessment.courseId(), assessment.departmentId());
        ensureMutable(assessment);

        Map<UUID, AssessmentQuestion> questionById = questions.findByAssessmentId(assessmentId)
                .stream()
                .collect(Collectors.toMap(AssessmentQuestion::id, Function.identity()));
        Map<UUID, CourseOutcome> coById =
                courseOutcomes.findAllByCourse(institutionId, assessment.courseId())
                        .stream()
                        .collect(Collectors.toMap(CourseOutcome::id, Function.identity()));

        Set<String> seenPairs = new HashSet<>();
        for (QuestionCoMappingCommand cmd : commands) {
            if (!questionById.containsKey(cmd.questionId())) {
                throw new NotFoundException("AssessmentQuestion", cmd.questionId());
            }
            if (!coById.containsKey(cmd.courseOutcomeId())) {
                throw new NotFoundException("CourseOutcome", cmd.courseOutcomeId());
            }
            if (cmd.mappingWeight() == null
                    || cmd.mappingWeight().compareTo(BigDecimal.ZERO) <= 0) {
                throw new ValidationException(
                        "mappingWeight", "Question CO mapping weight must be greater than zero.");
            }
            String pairKey = cmd.questionId() + ":" + cmd.courseOutcomeId();
            if (!seenPairs.add(pairKey)) {
                throw new ValidationException(
                        "mappings", "Duplicate questionId + courseOutcomeId entry.");
            }
        }

        List<QuestionCoMapping> current = questionCoMappings.findActiveByAssessmentId(assessmentId);
        Map<String, QuestionCoMapping> currentByPair = new HashMap<>();
        for (QuestionCoMapping mapping : current) {
            currentByPair.put(mapping.questionId() + ":" + mapping.courseOutcomeId(), mapping);
        }

        Instant now = Instant.now(clock);
        Set<String> keptPairs = new HashSet<>();
        List<QuestionCoMapping> result = new ArrayList<>();

        for (QuestionCoMappingCommand cmd : commands) {
            String pairKey = cmd.questionId() + ":" + cmd.courseOutcomeId();
            keptPairs.add(pairKey);
            QuestionCoMapping existing = currentByPair.get(pairKey);
            if (existing != null && existing.mappingWeight().compareTo(cmd.mappingWeight()) == 0) {
                result.add(existing);
                continue;
            }
            if (existing != null) {
                questionCoMappings.closeMapping(existing.id(), now, actorId);
            }
            int nextVersion = existing != null
                    ? existing.versionNo() + 1
                    : questionCoMappings.maxVersionNo(cmd.questionId(), cmd.courseOutcomeId()) + 1;
            AssessmentQuestion q = questionById.get(cmd.questionId());
            CourseOutcome co = coById.get(cmd.courseOutcomeId());
            QuestionCoMapping inserted = new QuestionCoMapping(
                    UUID.randomUUID(),
                    cmd.questionId(),
                    q.questionLabel(),
                    cmd.courseOutcomeId(),
                    co.coCode(),
                    cmd.mappingWeight(),
                    nextVersion,
                    existing == null ? null : existing.id(),
                    now,
                    null,
                    blankToNull(cmd.changeReason()),
                    now,
                    now);
            questionCoMappings.insert(inserted, actorId);
            result.add(inserted);
        }

        for (Map.Entry<String, QuestionCoMapping> entry : currentByPair.entrySet()) {
            if (!keptPairs.contains(entry.getKey())) {
                questionCoMappings.closeMapping(entry.getValue().id(), now, actorId);
            }
        }

        int staleCount = staleness.markCourseRunsStale(assessment.courseId(), actorId);
        audit.recordUpdate(
                "question_co_mapping",
                assessmentId,
                Map.of("count", current.size()),
                Map.of("count", result.size()),
                "QUESTION_CO_MAPPINGS_SAVED");

        return new CoMappingSaveResult(
                assessmentId,
                result,
                computeCoverage(new ArrayList<>(questionById.values()), result),
                staleCount > 0);
    }

    @Transactional
    public Assessment publish(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_PUBLISH, existing.courseId(), existing.departmentId());

        if (existing.status() != AssessmentStatus.DRAFT) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE,
                    "Only DRAFT assessments can be published.");
        }

        List<AssessmentQuestion> questionList = questions.findByAssessmentId(assessmentId);
        if (questionList.isEmpty()) {
            throw new ApiException(
                    ErrorCode.ASSESSMENT_INCOMPLETE,
                    "Cannot publish an assessment with no questions.");
        }

        Instant now = Instant.now(clock);
        assessments.updateStatus(
                assessmentId, AssessmentStatus.PUBLISHED, now, existing.lockedAt(), actorId);
        audit.record(
                AuditAction.PUBLISH,
                "assessments",
                assessmentId,
                Map.<String, Object>of("status", existing.status().name()),
                Map.<String, Object>of("status", AssessmentStatus.PUBLISHED.name()),
                "ASSESSMENT_PUBLISHED");

        return withStatus(existing, AssessmentStatus.PUBLISHED, now, existing.lockedAt(), now);
    }

    @Transactional
    public Assessment submit(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_SUBMIT, existing.courseId(), existing.departmentId());

        if (existing.status() == AssessmentStatus.LOCKED
                || existing.status() == AssessmentStatus.ARCHIVED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_LOCKED,
                    "Assessment is " + existing.status() + " and cannot be submitted.");
        }

        validateReadyForSubmissionOrLock(assessmentId);
        Instant now = Instant.now(clock);
        Instant publishedAt = existing.publishedAt() != null ? existing.publishedAt() : now;
        assessments.updateStatus(
                assessmentId, AssessmentStatus.PUBLISHED, publishedAt, null, actorId);
        audit.record(
                AuditAction.OTHER,
                "assessments",
                assessmentId,
                Map.<String, Object>of("status", existing.status().name()),
                Map.<String, Object>of("status", AssessmentStatus.PUBLISHED.name()),
                "ASSESSMENT_SUBMITTED");

        return withStatus(existing, AssessmentStatus.PUBLISHED, publishedAt, null, now);
    }

    @Transactional
    public Assessment lock(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);
        authorization.requireCourse(
                Permission.ASSESSMENT_LOCK, existing.courseId(), existing.departmentId());

        if (existing.status() == AssessmentStatus.ARCHIVED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE, "Archived assessments cannot be locked.");
        }
        if (existing.status() == AssessmentStatus.LOCKED) {
            return existing;
        }

        validateReadyForSubmissionOrLock(assessmentId);
        Instant now = Instant.now(clock);
        Instant publishedAt = existing.publishedAt() != null ? existing.publishedAt() : now;
        assessments.updateStatus(assessmentId, AssessmentStatus.LOCKED, publishedAt, now, actorId);
        audit.record(
                AuditAction.LOCK,
                "assessments",
                assessmentId,
                Map.<String, Object>of("status", existing.status().name()),
                Map.<String, Object>of("status", AssessmentStatus.LOCKED.name()),
                "ASSESSMENT_LOCKED");

        return withStatus(existing, AssessmentStatus.LOCKED, publishedAt, now, now);
    }

    @Transactional
    public Assessment unlock(UUID assessmentId, String reason) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment existing = findAssessmentOrThrow(institutionId, assessmentId);

        if (authorization.isAllowed(Permission.MARKS_UNLOCK, AccessContext.institution())) {
            authorization.requireInstitution(Permission.MARKS_UNLOCK);
        } else {
            authorization.requireCourse(
                    Permission.MARKS_UNLOCK_COURSE, existing.courseId(), existing.departmentId());
        }

        if (reason == null || reason.isBlank()) {
            throw new ValidationException("reason", "Unlock reason is required.");
        }
        if (existing.status() != AssessmentStatus.LOCKED) {
            throw new ConflictException(
                    ErrorCode.CONFLICT, "Assessment is not locked.");
        }

        Instant now = Instant.now(clock);
        assessments.updateStatus(
                assessmentId, AssessmentStatus.PUBLISHED, existing.publishedAt(), null, actorId);
        audit.record(
                AuditAction.UNLOCK,
                "assessments",
                assessmentId,
                Map.of("status", existing.status().name(), "lockedAt", existing.lockedAt()),
                Map.of("status", AssessmentStatus.PUBLISHED.name(), "reason", reason.strip()),
                "ASSESSMENT_UNLOCKED");

        return withStatus(existing, AssessmentStatus.PUBLISHED, existing.publishedAt(), null, now);
    }

    private void validateReadyForSubmissionOrLock(UUID assessmentId) {
        List<AssessmentQuestion> questionList = questions.findByAssessmentId(assessmentId);
        if (questionList.isEmpty()) {
            throw new ApiException(
                    ErrorCode.ASSESSMENT_INCOMPLETE,
                    "Assessment must contain at least one question.");
        }
        List<QuestionCoMapping> mappings = questionCoMappings.findActiveByAssessmentId(assessmentId);
        CoMappingCoverage coverage = computeCoverage(questionList, mappings);
        if (!coverage.unmappedQuestionLabels().isEmpty()) {
            throw new ApiException(
                    ErrorCode.ASSESSMENT_INCOMPLETE,
                    "All questions must be mapped to a CO before submit/lock. Unmapped: "
                            + String.join(", ", coverage.unmappedQuestionLabels()));
        }
    }

    private void instantiateFromTemplate(
            AssessmentTemplate template,
            UUID assessmentId,
            UUID actorId,
            Instant now,
            List<QuestionChoiceGroup> outGroups,
            List<AssessmentQuestion> outQuestions) {
        JsonNode root;
        try {
            root = objectMapper.readTree(
                    template.structureJson() == null ? "{}" : template.structureJson());
        } catch (Exception ex) {
            throw new ValidationException("configId", "Template structure JSON is invalid.");
        }

        int seq = 0;
        JsonNode groupsNode = root.path("groups");
        if (groupsNode.isArray()) {
            for (JsonNode g : groupsNode) {
                UUID groupId = UUID.randomUUID();
                int groupNo = g.path("group_no").asInt(outGroups.size() + 1);
                String groupName = g.path("name").asText("Group " + groupNo);
                SelectionRule rule = SelectionRule.valueOf(g.path("rule").asText("ALL"));
                Integer pick = g.hasNonNull("pick") && !g.path("pick").asText("").isBlank()
                        ? g.path("pick").asInt()
                        : null;
                String ruleDef = g.has("rule_definition") && g.get("rule_definition").isObject()
                        ? g.get("rule_definition").toString()
                        : "{}";

                QuestionChoiceGroup group = new QuestionChoiceGroup(
                        groupId,
                        assessmentId,
                        groupNo,
                        groupName,
                        rule,
                        pick,
                        ruleDef,
                        null,
                        now,
                        now);
                choiceGroups.insert(group, actorId);
                outGroups.add(group);

                JsonNode optionsNode = g.path("options");
                if (optionsNode.isArray()) {
                    for (JsonNode opt : optionsNode) {
                        String optionKey = opt.path("key").asText("Q");
                        JsonNode qArray = opt.path("questions");
                        if (qArray.isArray()) {
                            for (JsonNode qNode : qArray) {
                                seq++;
                                String label = qNode.path("label").asText("Q" + seq);
                                BigDecimal qMax = qNode.path("max").decimalValue();
                                AssessmentQuestion question = new AssessmentQuestion(
                                        UUID.randomUUID(),
                                        assessmentId,
                                        groupId,
                                        optionKey,
                                        seq,
                                        label,
                                        extractMainNo(label),
                                        extractSubLabel(label),
                                        null,
                                        qMax,
                                        now,
                                        now);
                                questions.insert(question, actorId);
                                outQuestions.add(question);
                            }
                        }
                    }
                }
            }
        }

        JsonNode ungrouped = root.path("ungrouped");
        if (ungrouped.isArray()) {
            for (JsonNode qNode : ungrouped) {
                seq++;
                String label = qNode.path("label").asText("Q" + seq);
                BigDecimal qMax = qNode.path("max").decimalValue();
                AssessmentQuestion question = new AssessmentQuestion(
                        UUID.randomUUID(),
                        assessmentId,
                        null,
                        null,
                        seq,
                        label,
                        extractMainNo(label),
                        extractSubLabel(label),
                        null,
                        qMax,
                        now,
                        now);
                questions.insert(question, actorId);
                outQuestions.add(question);
            }
        }
    }

    private CoMappingCoverage computeCoverage(
            List<AssessmentQuestion> questionList, List<QuestionCoMapping> mappings) {
        Set<UUID> mappedQuestionIds = new HashSet<>();
        Map<UUID, AssessmentQuestion> questionById = questionList.stream()
                .collect(Collectors.toMap(AssessmentQuestion::id, Function.identity()));
        Map<String, BigDecimal> coMax = new LinkedHashMap<>();

        for (QuestionCoMapping mapping : mappings) {
            mappedQuestionIds.add(mapping.questionId());
            AssessmentQuestion q = questionById.get(mapping.questionId());
            if (q != null) {
                BigDecimal weighted = q.maxMarks().multiply(mapping.mappingWeight());
                coMax.merge(mapping.coCode(), weighted, BigDecimal::add);
            }
        }

        List<String> unmapped = new ArrayList<>();
        for (AssessmentQuestion q : questionList) {
            if (!mappedQuestionIds.contains(q.id())) {
                unmapped.add(q.questionLabel());
            }
        }
        return new CoMappingCoverage(mappedQuestionIds.size(), questionList.size(), unmapped, coMax);
    }

    private void validateQuestionCommand(
            UUID assessmentId, UUID excludeQuestionId, QuestionCommand command) {
        if (command.sequenceNo() <= 0) {
            throw new ValidationException("sequenceNo", "sequenceNo must be greater than zero.");
        }
        if (command.maxMarks() == null || command.maxMarks().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("maxMarks", "Question maxMarks must be greater than zero.");
        }
        String label = command.questionLabel().strip();
        if (label.isEmpty()) {
            throw new ValidationException("questionLabel", "questionLabel is required.");
        }
        if (command.choiceGroupId() != null) {
            choiceGroups.findByIdAndAssessmentId(command.choiceGroupId(), assessmentId)
                    .orElseThrow(() -> new NotFoundException(
                            "QuestionChoiceGroup", command.choiceGroupId()));
            if (command.optionKey() == null || command.optionKey().isBlank()) {
                throw new ValidationException(
                        "optionKey", "optionKey is required when choiceGroupId is supplied.");
            }
        }
        if (questions.existsSequenceConflict(assessmentId, command.sequenceNo(), excludeQuestionId)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Sequence number " + command.sequenceNo() + " already exists.");
        }
        if (questions.existsLabelConflict(assessmentId, label, excludeQuestionId)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Question label '" + label + "' already exists in this assessment.");
        }
    }

    private void validateChoiceGroupRule(SelectionRule rule, Integer pickCount) {
        if (rule == SelectionRule.BEST_OF && (pickCount == null || pickCount < 1)) {
            throw new ValidationException(
                    "pickCount", "BEST_OF choice groups require pickCount >= 1.");
        }
        if (pickCount != null && pickCount < 1) {
            throw new ValidationException("pickCount", "pickCount must be at least 1.");
        }
    }

    private void ensureMutable(Assessment existing) {
        if (existing.status() == AssessmentStatus.LOCKED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_LOCKED,
                    "Assessment is locked; unlock it with an authorised reason before editing.");
        }
        if (existing.status() == AssessmentStatus.ARCHIVED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE,
                    "Archived assessments cannot be modified.");
        }
    }

    private void validateWeightage(BigDecimal weightage) {
        if (weightage != null
                && (weightage.compareTo(BigDecimal.ZERO) < 0
                        || weightage.compareTo(new BigDecimal("100")) > 0)) {
            throw new ValidationException("weightage", "weightage must be between 0 and 100.");
        }
    }

    private void validateOfferingHierarchy(
            UUID institutionId,
            Course course,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId) {
        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("AcademicYear", academicYearId));
        Semester semester = semesters.findById(institutionId, semesterId)
                .orElseThrow(() -> new NotFoundException("Semester", semesterId));
        if (!semester.academicYearId().equals(academicYearId)) {
            throw new ValidationException(
                    "semesterId", "Semester does not belong to the specified academicYearId.");
        }
        if (sectionId != null) {
            Section section = sections.findById(institutionId, sectionId)
                    .orElseThrow(() -> new NotFoundException("Section", sectionId));
            if (!section.departmentId().equals(course.departmentId())
                    || !section.academicYearId().equals(academicYearId)
                    || !section.semesterId().equals(semesterId)) {
                throw new ValidationException(
                        "sectionId", "Section does not match course department, year, or semester.");
            }
        }
    }

    private void validateParentAssessment(
            UUID institutionId, UUID courseId, UUID selfId, UUID parentAssessmentId) {
        if (parentAssessmentId == null) {
            return;
        }
        if (Objects.equals(selfId, parentAssessmentId)) {
            throw new ValidationException(
                    "parentAssessmentId", "Assessment cannot reference itself as parent.");
        }
        Assessment parent = findAssessmentOrThrow(institutionId, parentAssessmentId);
        if (!parent.courseId().equals(courseId)) {
            throw new ValidationException(
                    "parentAssessmentId", "Parent assessment belongs to a different course.");
        }
    }

    private Course findCourseOrThrow(UUID institutionId, UUID courseId) {
        return courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
    }

    private Assessment findAssessmentOrThrow(UUID institutionId, UUID assessmentId) {
        return assessments.findById(institutionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("Assessment", assessmentId));
    }

    private String normalizeJsonObject(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return "{}";
        }
        if (!node.isObject()) {
            throw new ValidationException(field, field + " must be a JSON object.");
        }
        return node.toString();
    }

    private static Assessment withStatus(
            Assessment existing,
            AssessmentStatus status,
            Instant publishedAt,
            Instant lockedAt,
            Instant updatedAt) {
        return new Assessment(
                existing.id(),
                existing.courseId(),
                existing.departmentId(),
                existing.academicYearId(),
                existing.semesterId(),
                existing.sectionId(),
                existing.configId(),
                existing.parentAssessmentId(),
                existing.assessmentType(),
                existing.assessmentCategory(),
                existing.assessmentName(),
                existing.componentLabel(),
                existing.assessmentDate(),
                status,
                existing.maxMarks(),
                existing.weightage(),
                existing.choiceRuleJson(),
                lockedAt,
                publishedAt,
                existing.createdAt(),
                updatedAt);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static Integer extractMainNo(String label) {
        String digits = label.replaceAll("\\D+", "");
        return digits.isEmpty() ? null : Integer.parseInt(digits);
    }

    private static String extractSubLabel(String label) {
        String nonDigits = label.replaceAll("\\d+", "");
        return nonDigits.isBlank() ? null : nonDigits;
    }
}
