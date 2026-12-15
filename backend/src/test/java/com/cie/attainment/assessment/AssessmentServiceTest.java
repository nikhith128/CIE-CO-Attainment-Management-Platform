package com.cie.attainment.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.assessment.AssessmentService.ChoiceGroupCommand;
import com.cie.attainment.assessment.AssessmentService.CoMappingSaveResult;
import com.cie.attainment.assessment.AssessmentService.CreateAssessmentCommand;
import com.cie.attainment.assessment.AssessmentService.QuestionCoMappingCommand;
import com.cie.attainment.assessment.AssessmentService.QuestionCommand;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.RolePermissionCatalog;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class AssessmentServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @Mock
    private AssessmentRepository assessments;

    @Mock
    private AssessmentTemplateRepository templates;

    @Mock
    private QuestionChoiceGroupRepository choiceGroups;

    @Mock
    private AssessmentQuestionRepository questions;

    @Mock
    private QuestionCoMappingRepository questionCoMappings;

    @Mock
    private CourseRepository courses;

    @Mock
    private CourseOutcomeRepository courseOutcomes;

    @Mock
    private AcademicYearRepository academicYears;

    @Mock
    private SemesterRepository semesters;

    @Mock
    private SectionRepository sections;

    @Mock
    private CalculationStalenessRepository staleness;

    @Mock
    private AuditService audit;

    private AssessmentService service;

    @BeforeEach
    void setUp() {
        service = new AssessmentService(
                assessments,
                templates,
                choiceGroups,
                questions,
                questionCoMappings,
                courses,
                courseOutcomes,
                academicYears,
                semesters,
                sections,
                staleness,
                new AuthorizationService(),
                audit,
                new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC));

        authenticateAs(
                FACULTY_ID,
                RoleCode.COURSE_FACULTY,
                ScopeType.COURSE,
                null,
                COURSE_ID);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsAssessmentFromTemplateWithChoiceGroupsAndQuestions() {
        UUID templateId = UUID.randomUUID();
        String structure = """
                {
                  "groups": [
                    {
                      "group_no": 1,
                      "name": "Group 1",
                      "rule": "BEST_OF",
                      "pick": 1,
                      "options": [
                        {"key": "Q1", "questions": [{"label": "1a", "max": 8}, {"label": "1b", "max": 7}]},
                        {"key": "Q2", "questions": [{"label": "2a", "max": 8}, {"label": "2b", "max": 7}]}
                      ]
                    }
                  ],
                  "ungrouped": []
                }
                """;
        AssessmentTemplate tpl = new AssessmentTemplate(
                templateId,
                null,
                null,
                "CIE-I",
                "CIE_I",
                AssessmentCategory.FORMATIVE,
                1,
                new BigDecimal("50"),
                null,
                structure,
                LocalDate.of(2026, 1, 1),
                null,
                NOW,
                NOW);
        stubCourseAndHierarchy();
        when(templates.findVisibleById(INST_ID, templateId)).thenReturn(Optional.of(tpl));

        var detail = service.create(
                COURSE_ID,
                new CreateAssessmentCommand(
                        YEAR_ID,
                        SEM_ID,
                        null,
                        templateId,
                        null,
                        null,
                        null,
                        "CIE-I Theory",
                        null,
                        LocalDate.of(2026, 9, 15),
                        null,
                        null,
                        null));

        assertThat(detail.assessment().assessmentType()).isEqualTo("CIE_I");
        assertThat(detail.assessment().maxMarks()).isEqualByComparingTo("50");
        assertThat(detail.choiceGroups()).hasSize(1);
        assertThat(detail.choiceGroups().get(0).selectionRule()).isEqualTo(SelectionRule.BEST_OF);
        assertThat(detail.questions()).hasSize(4);
        assertThat(detail.coverage().unmappedQuestionLabels()).containsExactly("1a", "1b", "2a", "2b");
    }

    @Test
    void rejectsBestOfChoiceGroupWithoutPositivePickCount() {
        UUID assessmentId = UUID.randomUUID();
        when(assessments.findById(INST_ID, assessmentId))
                .thenReturn(Optional.of(draftAssessment(assessmentId)));

        assertThatThrownBy(() -> service.saveChoiceGroups(
                assessmentId,
                List.of(new ChoiceGroupCommand(
                        null, 1, "Group 1", SelectionRule.BEST_OF, null, null, null))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("BEST_OF");
    }

    @Test
    void versionsCoMappingsAndMarksRunsStale() {
        UUID assessmentId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID co1Id = UUID.randomUUID();
        UUID oldMappingId = UUID.randomUUID();

        when(assessments.findById(INST_ID, assessmentId))
                .thenReturn(Optional.of(draftAssessment(assessmentId)));
        when(questions.findByAssessmentId(assessmentId))
                .thenReturn(List.of(question(q1Id, assessmentId, "1a", new BigDecimal("10"))));
        when(courseOutcomes.findAllByCourse(INST_ID, COURSE_ID))
                .thenReturn(List.of(co(co1Id, "CO1")));
        when(questionCoMappings.findActiveByAssessmentId(assessmentId))
                .thenReturn(List.of(new QuestionCoMapping(
                        oldMappingId,
                        q1Id,
                        "1a",
                        co1Id,
                        "CO1",
                        new BigDecimal("1.000"),
                        1,
                        null,
                        NOW.minusSeconds(60),
                        null,
                        null,
                        NOW.minusSeconds(60),
                        NOW.minusSeconds(60))));
        when(staleness.markCourseRunsStale(COURSE_ID, FACULTY_ID)).thenReturn(1);

        CoMappingSaveResult saved = service.saveCoMappings(
                assessmentId,
                List.of(new QuestionCoMappingCommand(
                        q1Id, co1Id, new BigDecimal("0.500"), "Split weightage")));

        assertThat(saved.calculationStale()).isTrue();
        assertThat(saved.mappings()).hasSize(1);
        assertThat(saved.mappings().get(0).versionNo()).isEqualTo(2);
        assertThat(saved.mappings().get(0).supersedesId()).isEqualTo(oldMappingId);
        verify(questionCoMappings).closeMapping(oldMappingId, NOW, FACULTY_ID);
        verify(questionCoMappings).insert(any(), eq(FACULTY_ID));
    }

    @Test
    void blocksSubmitWhenAnyQuestionLacksCoMapping() {
        UUID assessmentId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        when(assessments.findById(INST_ID, assessmentId))
                .thenReturn(Optional.of(draftAssessment(assessmentId)));
        when(questions.findByAssessmentId(assessmentId))
                .thenReturn(List.of(question(q1Id, assessmentId, "1a", new BigDecimal("10"))));
        when(questionCoMappings.findActiveByAssessmentId(assessmentId)).thenReturn(List.of());

        assertThatThrownBy(() -> service.submit(assessmentId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.ASSESSMENT_INCOMPLETE));
    }

    @Test
    void rejectsModifyingLockedAssessmentAndAllowsAuditedUnlockByHod() {
        UUID assessmentId = UUID.randomUUID();
        Assessment locked = new Assessment(
                assessmentId,
                COURSE_ID,
                DEPT_ID,
                YEAR_ID,
                SEM_ID,
                null,
                null,
                null,
                "CIE_I",
                AssessmentCategory.FORMATIVE,
                "CIE-I",
                null,
                null,
                AssessmentStatus.LOCKED,
                new BigDecimal("50"),
                null,
                "{}",
                NOW,
                NOW,
                NOW,
                NOW);
        when(assessments.findById(INST_ID, assessmentId)).thenReturn(Optional.of(locked));

        assertThatThrownBy(() -> service.addQuestion(
                assessmentId,
                new QuestionCommand(null, null, 1, "1a", 1, "a", null, new BigDecimal("5"))))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.ASSESSMENT_LOCKED));

        // Faculty cannot unlock
        assertThatThrownBy(() -> service.unlock(assessmentId, "Need correction"))
                .isInstanceOf(ForbiddenException.class);

        // Department HOD can unlock with reason
        authenticateAs(HOD_ID, RoleCode.HOD_REVIEWER, ScopeType.DEPARTMENT, DEPT_ID, null);
        Assessment unlocked = service.unlock(assessmentId, "Correction requested by faculty");
        assertThat(unlocked.status()).isEqualTo(AssessmentStatus.PUBLISHED);
        assertThat(unlocked.lockedAt()).isNull();
        verify(audit).record(eq(AuditAction.UNLOCK), eq("assessments"), eq(assessmentId), any(), any(), eq("ASSESSMENT_UNLOCKED"));
    }

    private void stubCourseAndHierarchy() {
        when(courses.findById(INST_ID, COURSE_ID))
                .thenReturn(Optional.of(new Course(
                        COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4"), "THEORY", 6, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID))
                .thenReturn(Optional.of(new AcademicYear(
                        YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30), AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID))
                .thenReturn(Optional.of(new Semester(
                        SEM_ID, YEAR_ID, 3, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31), NOW, NOW)));
    }

    private Assessment draftAssessment(UUID id) {
        return new Assessment(
                id,
                COURSE_ID,
                DEPT_ID,
                YEAR_ID,
                SEM_ID,
                null,
                null,
                null,
                "CIE_I",
                AssessmentCategory.FORMATIVE,
                "CIE-I",
                null,
                null,
                AssessmentStatus.DRAFT,
                new BigDecimal("50"),
                null,
                "{}",
                null,
                null,
                NOW,
                NOW);
    }

    private AssessmentQuestion question(UUID id, UUID assessmentId, String label, BigDecimal max) {
        return new AssessmentQuestion(
                id, assessmentId, null, null, 1, label, 1, "a", null, max, NOW, NOW);
    }

    private CourseOutcome co(UUID id, String code) {
        return new CourseOutcome(id, COURSE_ID, 1, code, "Statement", new BigDecimal("60"), NOW, NOW);
    }

    private void authenticateAs(
            UUID userId, RoleCode role, ScopeType scope, UUID deptId, UUID courseId) {
        List<UserRoleGrant> grantList =
                List.of(new UserRoleGrant(role.name(), scope, deptId, courseId, null));
        JwtPrincipal principal = new JwtPrincipal(
                userId,
                INST_ID,
                UUID.randomUUID(),
                NOW.plusSeconds(3600),
                grantList,
                RolePermissionCatalog.effectivePermissions(grantList));
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(principal, null));
    }
}
