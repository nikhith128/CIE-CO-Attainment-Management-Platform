package com.cie.attainment.actionplan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.actionplan.ActionPlanService.AddActionCommand;
import com.cie.attainment.actionplan.ActionPlanService.CreatePlanCommand;
import com.cie.attainment.actionplan.ActionPlanService.UpdateActionCommand;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.notification.NotificationService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ActionPlanServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();
    private static final UUID AUTHOR_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T04:00:00Z");

    private ActionPlanRepository plans;
    private CourseRepository courses;
    private AcademicYearRepository academicYears;
    private AuthorizationService auth;
    private AuditService audit;
    private NotificationService notifications;
    private ActionPlanService service;

    @BeforeEach
    void setUp() {
        plans = mock(ActionPlanRepository.class);
        courses = mock(CourseRepository.class);
        DepartmentRepository departments = mock(DepartmentRepository.class);
        academicYears = mock(AcademicYearRepository.class);
        SemesterRepository semesters = mock(SemesterRepository.class);
        CourseOutcomeRepository courseOutcomes = mock(CourseOutcomeRepository.class);
        auth = mock(AuthorizationService.class);
        audit = mock(AuditService.class);
        notifications = mock(NotificationService.class);

        when(auth.currentInstitutionId()).thenReturn(INST_ID);
        when(auth.currentUserId()).thenReturn(AUTHOR_ID);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(new AcademicYear(
                YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30),
                AcademicYearStatus.ACTIVE, NOW, NOW)));

        service = new ActionPlanService(
                plans, courses, departments, academicYears, semesters, courseOutcomes,
                auth, audit, notifications, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createAiDraftRequiresMetadataAndStartsInDraft() {
        CreatePlanCommand missingMeta = new CreatePlanCommand(
                YEAR_ID, null, null, null, null, null, "Improve CO3",
                new BigDecimal("60.00"), new BigDecimal("52.00"), "Low scores in CIE-II",
                true, null, null);
        assertThatThrownBy(() -> service.create(COURSE_ID, missingMeta))
                .isInstanceOf(ValidationException.class);

        CreatePlanCommand validAi = new CreatePlanCommand(
                YEAR_ID, null, null, null, null, null, "Improve CO3",
                new BigDecimal("60.00"), new BigDecimal("52.00"), "Low scores in CIE-II",
                true, Map.of("coCode", "CO3"), Map.of("model", "draft-assistant", "draftOnly", true));

        var created = service.create(COURSE_ID, validAi);
        assertThat(created.plan().status()).isEqualTo(ActionPlanStatus.DRAFT);
        assertThat(created.plan().gapValue()).isEqualByComparingTo("8.00");
        assertThat(created.plan().aiGenerated()).isTrue();
        verify(plans).insertPlan(any(), eq(AUTHOR_ID));
    }

    @Test
    void submitRequiresContentAndReviewEnforcesSeparationOfDutiesAndComments() {
        ActionPlan draft = planWithStatus(ActionPlanStatus.DRAFT, AUTHOR_ID, null);
        when(plans.findById(INST_ID, PLAN_ID)).thenReturn(Optional.of(draft));
        when(plans.findActions(PLAN_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> service.submit(PLAN_ID))
                .isInstanceOf(ValidationException.class);

        ActionPlan draftWithObs = new ActionPlan(
                PLAN_ID, INST_ID, DEPT_ID, COURSE_ID, YEAR_ID, null, null, null, null, null,
                "Improve CO3", new BigDecimal("60.00"), new BigDecimal("50.00"), new BigDecimal("10.00"),
                "Students struggled with inheritance", ActionPlanStatus.DRAFT, AUTHOR_ID,
                null, null, null, false, null, null, NOW, NOW);
        when(plans.findById(INST_ID, PLAN_ID)).thenReturn(Optional.of(draftWithObs));

        var submitted = service.submit(PLAN_ID);
        assertThat(submitted.plan().status()).isEqualTo(ActionPlanStatus.SUBMITTED);

        // Self-review blocked
        ActionPlan submittedPlan = planWithStatus(ActionPlanStatus.SUBMITTED, AUTHOR_ID, "Observation");
        when(plans.findById(INST_ID, PLAN_ID)).thenReturn(Optional.of(submittedPlan));
        assertThatThrownBy(() -> service.review(PLAN_ID, ActionPlanReviewDecision.APPROVED, "Looks good"))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ForbiddenException) e).errorCode())
                .isEqualTo(ErrorCode.ACTION_PLAN_SELF_REVIEW_FORBIDDEN);

        // HOD reviewer returning without comments is rejected
        when(auth.currentUserId()).thenReturn(HOD_ID);
        assertThatThrownBy(() -> service.review(PLAN_ID, ActionPlanReviewDecision.RETURNED, " "))
                .isInstanceOf(ValidationException.class);

        // HOD reviewer approving succeeds and notifies author
        var approved = service.review(PLAN_ID, ActionPlanReviewDecision.APPROVED, "Approved for next term");
        assertThat(approved.plan().status()).isEqualTo(ActionPlanStatus.APPROVED);
        assertThat(approved.plan().reviewerUserId()).isEqualTo(HOD_ID);
        verify(audit).record(eq(AuditAction.APPROVE), eq("action_plans"), eq(PLAN_ID), any(), any(), eq("Approved for next term"));
        verify(notifications).notifyUser(
                eq(INST_ID), eq(AUTHOR_ID), eq("ACTION_PLAN_APPROVED"), any(), eq("Approved for next term"),
                eq("action_plans"), eq(PLAN_ID), any(), eq(HOD_ID));
    }

    @Test
    void approvedPlanLocksTextButAllowsProgressUpdates() {
        ActionPlan approved = planWithStatus(ActionPlanStatus.APPROVED, AUTHOR_ID, "Obs");
        UUID actionId = UUID.randomUUID();
        ActionPlanAction existing = new ActionPlanAction(
                actionId, PLAN_ID, 1, "Conduct remedial lab", AUTHOR_ID,
                LocalDate.of(2027, 1, 15), ActionItemStatus.PENDING, null, null, null, NOW, NOW);
        when(plans.findById(INST_ID, PLAN_ID)).thenReturn(Optional.of(approved));
        when(plans.findAction(PLAN_ID, actionId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.addAction(
                PLAN_ID, new AddActionCommand(2, "New", AUTHOR_ID, null, ActionItemStatus.PENDING, null, null)))
                .isInstanceOf(ConflictException.class)
                .extracting(e -> ((ConflictException) e).errorCode())
                .isEqualTo(ErrorCode.ACTION_PLAN_STATE_INVALID);

        assertThatThrownBy(() -> service.updateAction(
                PLAN_ID, actionId,
                new UpdateActionCommand("Changed text", AUTHOR_ID, null, ActionItemStatus.COMPLETED, "Done", "Improved")))
                .isInstanceOf(ConflictException.class);

        var updated = service.updateAction(
                PLAN_ID, actionId,
                new UpdateActionCommand("Conduct remedial lab", AUTHOR_ID, null, ActionItemStatus.COMPLETED,
                        "Conducted 2 sessions", "+12% pass rate"));
        assertThat(updated.status()).isEqualTo(ActionItemStatus.COMPLETED);
        assertThat(updated.completedAt()).isEqualTo(NOW);
        verify(auth, org.mockito.Mockito.times(3)).requireCourse(Permission.ACTIONPLAN_WRITE, COURSE_ID, DEPT_ID);
    }

    private static ActionPlan planWithStatus(ActionPlanStatus status, UUID authorId, String obs) {
        return new ActionPlan(
                PLAN_ID, INST_ID, DEPT_ID, COURSE_ID, YEAR_ID, null, null, null, null, null,
                "Improve CO3", new BigDecimal("60.00"), new BigDecimal("50.00"), new BigDecimal("10.00"),
                obs, status, authorId, null, null, null, false, null, null, NOW, NOW);
    }
}
