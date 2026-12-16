package com.cie.attainment.survey;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course End Survey (CES) lifecycle, submission, anonymity preservation, and raw distribution
 * analytics. Indirect CO attainment calculation remains fail-closed pending OQ-04, OQ-06, and OQ-25.
 */
@Service
public class SurveyService {

    private static final List<Map<String, Object>> DEFAULT_SCALE = List.of(
            Map.of("value", 0, "label", "Zero (No Ability)"),
            Map.of("value", 1, "label", "One (Some Ability)"),
            Map.of("value", 2, "label", "Two (Adequate Ability)"),
            Map.of("value", 3, "label", "Three (More than Adequate Ability)"),
            Map.of("value", 4, "label", "Four (High Ability)"));

    private final SurveyRepository surveys;
    private final CourseRepository courses;
    private final CourseOutcomeRepository courseOutcomes;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public SurveyService(
            SurveyRepository surveys,
            CourseRepository courses,
            CourseOutcomeRepository courseOutcomes,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            StudentRepository students,
            EnrollmentRepository enrollments,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.surveys = surveys;
        this.courses = courses;
        this.courseOutcomes = courseOutcomes;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.students = students;
        this.enrollments = enrollments;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    public record SurveyDetails(SurveyTemplate template, List<SurveyQuestion> questions) {
    }

    public record CreateSurveyCommand(
            UUID parentTemplateId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            String name,
            String description,
            SurveyAnonymityMode anonymityMode,
            List<Map<String, Object>> ratingScale,
            Instant opensAt,
            Instant closesAt,
            List<QuestionInput> questions) {
    }

    public record UpdateSurveyCommand(
            String name,
            String description,
            SurveyAnonymityMode anonymityMode,
            List<Map<String, Object>> ratingScale,
            Instant opensAt,
            Instant closesAt,
            List<QuestionInput> questions) {
    }

    public record QuestionInput(
            int sequenceNo,
            String questionText,
            SurveyQuestionType questionType,
            UUID courseOutcomeId,
            List<String> options,
            boolean required,
            List<Integer> countedRatingValues,
            boolean includeInAttainment) {
    }

    public record AnswerInput(UUID questionId, Integer ratingValue, String textValue, String choiceValue) {
    }

    public record MySurveyResponse(
            UUID surveyId,
            boolean submitted,
            SurveyAnonymityMode anonymityMode,
            List<SurveyResponseAnswer> answers) {
    }

    public record QuestionDistribution(
            UUID questionId,
            int sequenceNo,
            String questionText,
            SurveyQuestionType questionType,
            UUID courseOutcomeId,
            Map<Integer, Long> ratingCounts,
            long totalResponses) {
    }

    public record SurveyAnalytics(
            UUID surveyId,
            UUID courseId,
            SurveyStatus status,
            long respondentCount,
            long enrolledCount,
            BigDecimal responseRatePercent,
            String indirectAttainmentStatus,
            BigDecimal indirectPercent,
            BigDecimal indirectLevel,
            List<QuestionDistribution> questions) {
    }

    @Transactional(readOnly = true)
    public List<SurveyTemplate> listTemplates() {
        authorization.require(Permission.CONFIG_READ);
        return surveys.findInstitutionTemplates(authorization.currentInstitutionId());
    }

    @Transactional(readOnly = true)
    public List<SurveyTemplate> listByCourse(UUID courseId) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireAny(
                Permission.SURVEY_READ,
                AccessContext.course(course.id(), course.departmentId()),
                Permission.COURSE_READ_DEPARTMENT,
                AccessContext.department(course.departmentId()));
        return surveys.findCourseSurveys(institutionId, course.id());
    }

    @Transactional(readOnly = true)
    public SurveyDetails get(UUID surveyId) {
        UUID institutionId = authorization.currentInstitutionId();
        SurveyTemplate template = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        authorizeSurveyRead(institutionId, template);
        return new SurveyDetails(template, surveys.findQuestions(template.id()));
    }

    @Transactional
    public SurveyDetails createForCourse(UUID courseId, CreateSurveyCommand cmd) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.SURVEY_MANAGE, course.id(), course.departmentId());

        if (cmd.academicYearId() == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        academicYears.findById(institutionId, cmd.academicYearId())
                .orElseThrow(() -> new NotFoundException("Academic year", cmd.academicYearId()));
        if (cmd.semesterId() != null) {
            var sem = semesters.findById(institutionId, cmd.semesterId())
                    .orElseThrow(() -> new NotFoundException("Semester", cmd.semesterId()));
            if (!cmd.academicYearId().equals(sem.academicYearId())) {
                throw new ValidationException("semesterId", "Semester does not belong to the academic year.");
            }
        }

        validateWindow(cmd.opensAt(), cmd.closesAt());
        SurveyTemplate parent = cmd.parentTemplateId() == null
                ? null
                : surveys.findById(institutionId, cmd.parentTemplateId())
                        .orElseThrow(() -> new NotFoundException("Survey template", cmd.parentTemplateId()));

        List<Map<String, Object>> scale = cmd.ratingScale() != null && !cmd.ratingScale().isEmpty()
                ? cmd.ratingScale()
                : (parent != null && !parent.ratingScale().isEmpty() ? parent.ratingScale() : DEFAULT_SCALE);
        validateRatingScale(scale);

        String name = TextNormalizer.required(cmd.name(), "name");
        SurveyAnonymityMode anonymity = cmd.anonymityMode() != null
                ? cmd.anonymityMode()
                : (parent != null ? parent.anonymityMode() : SurveyAnonymityMode.NAMED);

        Instant now = clock.instant();
        UUID surveyId = UUID.randomUUID();
        UUID actorId = authorization.currentUserId();
        SurveyTemplate created = new SurveyTemplate(
                surveyId, institutionId, parent == null ? null : parent.id(),
                course.id(), cmd.academicYearId(), cmd.semesterId(), cmd.sectionId(),
                name, TextNormalizer.optional(cmd.description()), 1, SurveyStatus.DRAFT,
                anonymity, scale, cmd.opensAt(), cmd.closesAt(), false, now, now);

        List<SurveyQuestion> questions = buildQuestions(
                institutionId, course.id(), surveyId, cmd.questions(), parent, now);

        surveys.insertTemplate(created, actorId);
        surveys.insertQuestions(questions, actorId);
        audit.recordCreate("survey_templates", surveyId, Map.of(
                "courseId", course.id().toString(),
                "name", name,
                "anonymityMode", anonymity.name(),
                "questionCount", questions.size()));
        return new SurveyDetails(created, questions);
    }

    @Transactional
    public SurveyDetails update(UUID surveyId, UpdateSurveyCommand cmd) {
        UUID institutionId = authorization.currentInstitutionId();
        SurveyTemplate existing = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        if (existing.courseId() == null) {
            throw new ConflictException("System default survey templates cannot be modified directly.");
        }
        Course course = courses.findById(institutionId, existing.courseId())
                .orElseThrow(() -> new NotFoundException("Course", existing.courseId()));
        authorization.requireCourse(Permission.SURVEY_MANAGE, course.id(), course.departmentId());

        if (existing.status() != SurveyStatus.DRAFT) {
            throw new ConflictException("Survey in status '" + existing.status() + "' cannot be edited.");
        }

        validateWindow(cmd.opensAt(), cmd.closesAt());
        List<Map<String, Object>> scale = cmd.ratingScale() != null && !cmd.ratingScale().isEmpty()
                ? cmd.ratingScale()
                : existing.ratingScale();
        validateRatingScale(scale);

        String name = TextNormalizer.required(cmd.name(), "name");
        SurveyAnonymityMode anonymity = cmd.anonymityMode() == null ? existing.anonymityMode() : cmd.anonymityMode();
        Instant now = clock.instant();
        UUID actorId = authorization.currentUserId();

        SurveyTemplate updated = new SurveyTemplate(
                existing.id(), existing.institutionId(), existing.parentTemplateId(), existing.courseId(),
                existing.academicYearId(), existing.semesterId(), existing.sectionId(),
                name, TextNormalizer.optional(cmd.description()), existing.versionNo(),
                existing.status(), anonymity, scale, cmd.opensAt(), cmd.closesAt(),
                existing.isDefault(), existing.createdAt(), now);

        surveys.updateTemplate(updated, actorId);
        List<SurveyQuestion> questions;
        if (cmd.questions() != null) {
            questions = buildQuestions(institutionId, course.id(), existing.id(), cmd.questions(), null, now);
            surveys.softDeleteQuestions(existing.id(), actorId);
            surveys.insertQuestions(questions, actorId);
        } else {
            questions = surveys.findQuestions(existing.id());
        }

        audit.recordUpdate("survey_templates", existing.id(),
                Map.of("name", existing.name()), Map.of("name", updated.name()), null);
        return new SurveyDetails(updated, questions);
    }

    @Transactional
    public SurveyTemplate publish(UUID surveyId, Instant opensAt, Instant closesAt) {
        UUID institutionId = authorization.currentInstitutionId();
        SurveyTemplate existing = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        Course course = requireManageableCourse(institutionId, existing);

        if (existing.status() != SurveyStatus.DRAFT) {
            throw new ConflictException("Only DRAFT surveys can be published.");
        }
        List<SurveyQuestion> questions = surveys.findQuestions(existing.id());
        if (questions.isEmpty()) {
            throw new ValidationException("questions", "At least one question is required before publishing.");
        }
        Instant nextOpens = opensAt != null ? opensAt : existing.opensAt();
        Instant nextCloses = closesAt != null ? closesAt : existing.closesAt();
        validateWindow(nextOpens, nextCloses);

        UUID actorId = authorization.currentUserId();
        Instant now = clock.instant();
        SurveyTemplate published = new SurveyTemplate(
                existing.id(), existing.institutionId(), existing.parentTemplateId(), course.id(),
                existing.academicYearId(), existing.semesterId(), existing.sectionId(),
                existing.name(), existing.description(), existing.versionNo(),
                SurveyStatus.PUBLISHED, existing.anonymityMode(), existing.ratingScale(),
                nextOpens, nextCloses, existing.isDefault(), existing.createdAt(), now);
        surveys.updateTemplate(published, actorId);
        audit.recordAction(AuditAction.PUBLISH, "survey_templates", existing.id(), "SURVEY_PUBLISHED");
        return published;
    }

    @Transactional
    public SurveyTemplate close(UUID surveyId) {
        UUID institutionId = authorization.currentInstitutionId();
        SurveyTemplate existing = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        requireManageableCourse(institutionId, existing);

        if (existing.status() != SurveyStatus.PUBLISHED) {
            throw new ConflictException("Only PUBLISHED surveys can be closed.");
        }
        UUID actorId = authorization.currentUserId();
        Instant now = clock.instant();
        SurveyTemplate closed = new SurveyTemplate(
                existing.id(), existing.institutionId(), existing.parentTemplateId(), existing.courseId(),
                existing.academicYearId(), existing.semesterId(), existing.sectionId(),
                existing.name(), existing.description(), existing.versionNo(),
                SurveyStatus.CLOSED, existing.anonymityMode(), existing.ratingScale(),
                existing.opensAt(), existing.closesAt(), existing.isDefault(), existing.createdAt(), now);
        surveys.updateTemplate(closed, actorId);
        audit.recordAction(AuditAction.UPDATE, "survey_templates", existing.id(), "SURVEY_CLOSED");
        return closed;
    }

    @Transactional
    public MySurveyResponse submitResponse(UUID surveyId, List<AnswerInput> answers) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        authorization.requireSelf(Permission.SURVEY_RESPOND_SELF, actorId);

        SurveyTemplate survey = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        Student student = resolveEnrolledStudent(institutionId, actorId, survey);

        if (survey.status() != SurveyStatus.PUBLISHED) {
            throw new ConflictException(
                    ErrorCode.SURVEY_NOT_PUBLISHED,
                    "Survey is not accepting responses (status: " + survey.status() + ").");
        }
        Instant now = clock.instant();
        if ((survey.opensAt() != null && now.isBefore(survey.opensAt()))
                || (survey.closesAt() != null && now.isAfter(survey.closesAt()))) {
            throw new ConflictException(ErrorCode.SURVEY_CLOSED, "Survey response window is closed.");
        }
        if (surveys.hasRespondentSubmitted(survey.id(), student.id())) {
            throw new ConflictException(
                    ErrorCode.SURVEY_DUPLICATE_RESPONSE,
                    "You have already submitted a response for this survey.");
        }

        List<SurveyQuestion> questions = surveys.findQuestions(survey.id());
        Map<UUID, SurveyQuestion> questionMap = new HashMap<>();
        for (SurveyQuestion q : questions) {
            questionMap.put(q.id(), q);
        }

        if (answers == null || answers.isEmpty()) {
            throw new ValidationException(ErrorCode.SURVEY_QUESTION_INVALID, "answers", "answers must not be empty.");
        }

        Set<UUID> seen = new HashSet<>();
        UUID submissionId = UUID.randomUUID();
        UUID responseStudentId = survey.anonymityMode() == SurveyAnonymityMode.ANONYMOUS ? null : student.id();
        List<SurveyResponseAnswer> rows = new java.util.ArrayList<>(answers.size());

        for (AnswerInput a : answers) {
            if (a.questionId() == null || !seen.add(a.questionId())) {
                throw new ValidationException(
                        ErrorCode.SURVEY_QUESTION_INVALID, "answers", "Duplicate or missing questionId.");
            }
            SurveyQuestion q = questionMap.get(a.questionId());
            if (q == null) {
                throw new ValidationException(
                        ErrorCode.SURVEY_QUESTION_INVALID, "questionId", "Question does not belong to this survey.");
            }
            validateAnswerForQuestion(q, a);
            rows.add(new SurveyResponseAnswer(
                    UUID.randomUUID(),
                    survey.id(),
                    q.id(),
                    submissionId,
                    responseStudentId,
                    a.ratingValue(),
                    TextNormalizer.optional(a.textValue()),
                    TextNormalizer.optional(a.choiceValue()),
                    now));
        }

        for (SurveyQuestion q : questions) {
            if (q.required() && !seen.contains(q.id())) {
                throw new ValidationException(
                        ErrorCode.SURVEY_QUESTION_INVALID,
                        "answers",
                        "Required survey question #" + q.sequenceNo() + " must be answered.");
            }
        }

        surveys.insertRespondent(UUID.randomUUID(), survey.id(), student.id(), now, actorId);
        surveys.insertResponses(rows, actorId);
        audit.recordAction(AuditAction.INSERT, "survey_respondents", survey.id(), "SURVEY_RESPONSE_SUBMITTED");

        return new MySurveyResponse(
                survey.id(),
                true,
                survey.anonymityMode(),
                survey.anonymityMode() == SurveyAnonymityMode.ANONYMOUS ? List.of() : rows);
    }

    @Transactional(readOnly = true)
    public MySurveyResponse getMyResponse(UUID surveyId) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        authorization.requireSelf(Permission.SURVEY_RESPOND_SELF, actorId);

        SurveyTemplate survey = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        Student student = resolveEnrolledStudent(institutionId, actorId, survey);

        boolean submitted = surveys.hasRespondentSubmitted(survey.id(), student.id());
        List<SurveyResponseAnswer> answers = (submitted && survey.anonymityMode() == SurveyAnonymityMode.NAMED)
                ? surveys.findNamedStudentResponses(survey.id(), student.id())
                : List.of();
        return new MySurveyResponse(survey.id(), submitted, survey.anonymityMode(), answers);
    }

    @Transactional(readOnly = true)
    public SurveyAnalytics getAnalytics(UUID surveyId) {
        UUID institutionId = authorization.currentInstitutionId();
        SurveyTemplate survey = surveys.findById(institutionId, surveyId)
                .orElseThrow(() -> new NotFoundException("Survey", surveyId));
        if (survey.courseId() == null) {
            throw new NotFoundException("Survey", surveyId);
        }
        Course course = courses.findById(institutionId, survey.courseId())
                .orElseThrow(() -> new NotFoundException("Course", survey.courseId()));
        authorization.requireAny(
                Permission.SURVEY_READ,
                AccessContext.course(course.id(), course.departmentId()),
                Permission.COURSE_READ_DEPARTMENT,
                AccessContext.department(course.departmentId()));

        long respondents = surveys.countRespondents(survey.id());
        long enrolled = (survey.academicYearId() != null && survey.semesterId() != null)
                ? enrollments.findEnrolledStudentIds(course.id(), survey.academicYearId(), survey.semesterId()).size()
                : 0L;
        BigDecimal responseRate = enrolled > 0
                ? BigDecimal.valueOf(respondents)
                        .multiply(new BigDecimal("100"))
                        .divide(BigDecimal.valueOf(enrolled), 2, RoundingMode.UP)
                : null;

        Map<UUID, Map<Integer, Long>> countsByQuestion = surveys.countRatingDistribution(survey.id());
        List<SurveyQuestion> questions = surveys.findQuestions(survey.id());
        List<QuestionDistribution> dist = questions.stream().map(q -> {
            Map<Integer, Long> qCounts = countsByQuestion.getOrDefault(q.id(), Map.of());
            long total = qCounts.values().stream().mapToLong(Long::longValue).sum();
            return new QuestionDistribution(
                    q.id(), q.sequenceNo(), q.questionText(), q.questionType(), q.courseOutcomeId(),
                    qCounts, total);
        }).toList();

        // [PROVISIONAL OQ-04/OQ-06/OQ-25] ALL_RATINGS (0-4 weighted mean), simple MEAN per CO, 50% min response rate.
        String statusLabel;
        BigDecimal indirectPercent = null;
        BigDecimal indirectLevel = null;
        if (respondents <= 0) {
            statusLabel = "PROVISIONAL_NO_RESPONSES";
        } else if (responseRate != null && responseRate.compareTo(new BigDecimal("50")) < 0) {
            statusLabel = "PROVISIONAL_INSUFFICIENT_RESPONSE_RATE";
        } else {
            List<BigDecimal> questionScores = new java.util.ArrayList<>();
            for (SurveyQuestion q : questions) {
                if (q.questionType() != SurveyQuestionType.RATING || !q.includeInAttainment()) {
                    continue;
                }
                Map<Integer, Long> qCounts = countsByQuestion.getOrDefault(q.id(), Map.of());
                long weighted = 0L;
                long total = 0L;
                for (Map.Entry<Integer, Long> entry : qCounts.entrySet()) {
                    if (entry.getKey() != null && entry.getKey() >= 0 && entry.getKey() <= 4 && entry.getValue() != null) {
                        weighted += entry.getKey() * entry.getValue();
                        total += entry.getValue();
                    }
                }
                if (total > 0) {
                    BigDecimal qPct = BigDecimal.valueOf(weighted)
                            .multiply(new BigDecimal("100"))
                            .divide(BigDecimal.valueOf(total * 4L), 2, RoundingMode.UP);
                    questionScores.add(qPct);
                }
            }
            if (questionScores.isEmpty()) {
                statusLabel = "PROVISIONAL_NO_ATT_QUESTIONS";
            } else {
                statusLabel = "PROVISIONAL_COMPUTED";
                BigDecimal sum = questionScores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                indirectPercent = sum.divide(BigDecimal.valueOf(questionScores.size()), 2, RoundingMode.UP);
                indirectLevel = provisionalLevel(indirectPercent);
            }
        }

        return new SurveyAnalytics(
                survey.id(),
                course.id(),
                survey.status(),
                respondents,
                enrolled,
                responseRate,
                statusLabel,
                indirectPercent,
                indirectLevel,
                dist);
    }

    private static BigDecimal provisionalLevel(BigDecimal pct) {
        if (pct.compareTo(new BigDecimal("50")) < 0) {
            return BigDecimal.ZERO;
        }
        if (pct.compareTo(new BigDecimal("60")) < 0) {
            return BigDecimal.ONE;
        }
        if (pct.compareTo(new BigDecimal("70")) < 0) {
            return new BigDecimal("2");
        }
        return new BigDecimal("3");
    }

    private Course requireManageableCourse(UUID institutionId, SurveyTemplate survey) {
        if (survey.courseId() == null) {
            throw new ConflictException("Default survey templates cannot be published or closed as course surveys.");
        }
        Course course = courses.findById(institutionId, survey.courseId())
                .orElseThrow(() -> new NotFoundException("Course", survey.courseId()));
        authorization.requireCourse(Permission.SURVEY_MANAGE, course.id(), course.departmentId());
        return course;
    }

    private void authorizeSurveyRead(UUID institutionId, SurveyTemplate template) {
        if (template.courseId() == null) {
            authorization.require(Permission.CONFIG_READ);
            return;
        }
        Course course = courses.findById(institutionId, template.courseId())
                .orElseThrow(() -> new NotFoundException("Course", template.courseId()));
        if (authorization.isAllowed(Permission.SURVEY_READ, AccessContext.course(course.id(), course.departmentId()))
                || authorization.isAllowed(Permission.COURSE_READ_DEPARTMENT, AccessContext.department(course.departmentId()))) {
            return;
        }
        UUID actorId = authorization.currentUserId();
        if (authorization.isAllowed(Permission.SURVEY_RESPOND_SELF, AccessContext.self(actorId))) {
            resolveEnrolledStudent(institutionId, actorId, template);
            return;
        }
        throw new ForbiddenException(AuthorizationService.DENIED_MESSAGE);
    }

    private Student resolveEnrolledStudent(UUID institutionId, UUID actorId, SurveyTemplate survey) {
        if (survey.courseId() == null || survey.academicYearId() == null || survey.semesterId() == null) {
            throw new NotFoundException("Survey", survey.id());
        }
        Student student = students.findByUserId(institutionId, actorId)
                .orElseThrow(() -> new ForbiddenException("No student profile is linked to this account."));
        boolean enrolled = enrollments.existsEnrollment(
                student.id(), survey.courseId(), survey.academicYearId(), survey.semesterId());
        if (!enrolled) {
            throw new ForbiddenException("Student is not enrolled in this course offering.");
        }
        return student;
    }

    private List<SurveyQuestion> buildQuestions(
            UUID institutionId,
            UUID courseId,
            UUID surveyId,
            List<QuestionInput> inputs,
            SurveyTemplate parent,
            Instant now) {
        if (inputs == null || inputs.isEmpty()) {
            if (parent == null) {
                return List.of();
            }
            return surveys.findQuestions(parent.id()).stream()
                    .map(q -> new SurveyQuestion(
                            UUID.randomUUID(), surveyId, q.sequenceNo(), q.questionText(),
                            q.questionType(), q.courseOutcomeId(), q.options(), q.required(),
                            q.countedRatingValues(), q.includeInAttainment(), now, now))
                    .toList();
        }
        Set<Integer> seqs = new HashSet<>();
        List<SurveyQuestion> built = new java.util.ArrayList<>(inputs.size());
        for (QuestionInput q : inputs) {
            if (q.sequenceNo() <= 0 || !seqs.add(q.sequenceNo())) {
                throw new ValidationException("questions", "Question sequenceNo must be positive and unique.");
            }
            if (q.courseOutcomeId() != null) {
                CourseOutcome co = courseOutcomes.findById(institutionId, q.courseOutcomeId())
                        .orElseThrow(() -> new NotFoundException("Course outcome", q.courseOutcomeId()));
                if (!courseId.equals(co.courseId())) {
                    throw new ValidationException("courseOutcomeId", "Course outcome does not belong to this course.");
                }
            }
            if (q.countedRatingValues() != null) {
                for (Integer val : q.countedRatingValues()) {
                    if (val == null || val < 0 || val > 4) {
                        throw new ValidationException("countedRatingValues", "Rating values must be between 0 and 4.");
                    }
                }
            }
            built.add(new SurveyQuestion(
                    UUID.randomUUID(),
                    surveyId,
                    q.sequenceNo(),
                    TextNormalizer.required(q.questionText(), "questionText"),
                    q.questionType() == null ? SurveyQuestionType.RATING : q.questionType(),
                    q.courseOutcomeId(),
                    q.options(),
                    q.required(),
                    q.countedRatingValues(),
                    q.includeInAttainment(),
                    now,
                    now));
        }
        return built;
    }

    private static void validateWindow(Instant opensAt, Instant closesAt) {
        if (opensAt != null && closesAt != null && !closesAt.isAfter(opensAt)) {
            throw new ValidationException("closesAt", "closesAt must be after opensAt.");
        }
    }

    private static void validateRatingScale(List<Map<String, Object>> scale) {
        for (Map<String, Object> item : scale) {
            Object v = item.get("value");
            if (!(v instanceof Number n)) {
                throw new ValidationException("ratingScale", "Each ratingScale entry must have numeric 'value'.");
            }
            int iv = n.intValue();
            if (iv < 0 || iv > 4) {
                throw new ValidationException("ratingScale", "Rating scale values must be between 0 and 4.");
            }
        }
    }

    private static void validateAnswerForQuestion(SurveyQuestion q, AnswerInput a) {
        if (q.questionType() == SurveyQuestionType.RATING) {
            if (a.ratingValue() == null || a.ratingValue() < 0 || a.ratingValue() > 4) {
                throw new ValidationException(
                        ErrorCode.SURVEY_QUESTION_INVALID,
                        "ratingValue",
                        "RATING question requires ratingValue between 0 and 4.");
            }
        } else if (a.ratingValue() == null
                && TextNormalizer.optional(a.textValue()) == null
                && TextNormalizer.optional(a.choiceValue()) == null) {
            throw new ValidationException(
                    ErrorCode.SURVEY_QUESTION_INVALID,
                    "answers",
                    "Answer must provide ratingValue, textValue, or choiceValue.");
        }
    }
}
