package com.cie.attainment.calculation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CalculationServicesTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID RUN_ID = UUID.randomUUID();
    private static final UUID POLICY_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    private CourseRepository courses;
    private AuthorizationService authorization;
    private CalculationPolicyRepository policies;
    private CalculationRunRepository runs;
    private CalculationResultRepository results;
    private CalculationInputLoader inputLoader;
    private AuditService audit;

    @BeforeEach
    void setUp() {
        courses = mock(CourseRepository.class);
        authorization = mock(AuthorizationService.class);
        policies = mock(CalculationPolicyRepository.class);
        runs = mock(CalculationRunRepository.class);
        results = mock(CalculationResultRepository.class);
        inputLoader = mock(CalculationInputLoader.class);
        audit = mock(AuditService.class);

        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
    }

    @Test
    void dashboardUsesRoundUpAndGapToTargetForBelowTargetCount() {
        CalculationResultService service = new CalculationResultService(runs, results, courses, authorization);

        CalculationRun run = new CalculationRun(
                RUN_ID, COURSE_ID, POLICY_ID, CalculationRunType.FULL, CalculationRunStatus.SUCCEEDED,
                true, "a".repeat(64), null, ACTOR_ID, CalculationTriggerReason.MANUAL,
                10, null, null, NOW, NOW, Map.of(), NOW, NOW);
        when(runs.findCurrentSucceeded(COURSE_ID)).thenReturn(Optional.of(run));

        // Direct averages: (1.00 + 2.00 + 1.00) / 3 = 1.3333... -> ROUNDUP = 1.34 (not 1.33)
        // CO1 has gap 0.00 (meets target), CO2 has gap 5.00 (below target), CO3 has gap 0.00.
        when(results.findCoAttainmentsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of(
                coRow(1, "CO1", "60.00", "1.00", "0.00"),
                coRow(2, "CO2", "60.00", "2.00", "5.00"),
                coRow(3, "CO3", "60.00", "1.00", "0.00")));

        CalculationResultService.DashboardSnapshot dash = service.dashboard(COURSE_ID, null);

        assertThat(dash.averageDirectAttainment()).isEqualByComparingTo("1.34");
        assertThat(dash.cosBelowTarget()).isEqualTo(1L);
        verify(authorization).requireCourse(Permission.CALCULATION_READ, COURSE_ID, DEPT_ID);
    }

    @Test
    void triggerComputesValidInputHashRejectsDuplicateActiveRunAndAudits() {
        CalculationTriggerService service = new CalculationTriggerService(
                courses, authorization, policies, runs, results, inputLoader, audit);

        when(runs.existsActiveRun(COURSE_ID)).thenReturn(true);
        assertThatThrownBy(() -> service.trigger(COURSE_ID, CalculationTriggerReason.MANUAL))
                .isInstanceOf(ConflictException.class)
                .extracting(e -> ((ConflictException) e).errorCode())
                .isEqualTo(ErrorCode.CALCULATION_ALREADY_RUNNING);

        when(runs.existsActiveRun(COURSE_ID)).thenReturn(false);
        when(policies.findEffectiveApproved(eq(INST_ID), any(LocalDate.class))).thenReturn(Optional.of(approvedPolicy()));
        when(results.findCourseContext(COURSE_ID)).thenReturn(Optional.of(
                new CourseContext(COURSE_ID, DEPT_ID, INST_ID, YEAR_ID, SEM_ID)));
        when(runs.findCurrentOrLatestUsable(COURSE_ID)).thenReturn(Optional.empty());

        UUID coId = UUID.randomUUID();
        UUID stuId = UUID.randomUUID();
        UUID assId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        when(inputLoader.load(COURSE_ID, INST_ID)).thenReturn(new CalculationInput(
                COURSE_ID,
                List.of(new CourseOutcomeInput(coId, 1, "CO1", null)),
                List.of(new StudentInput(stuId, "1BM23CS001", "Student One")),
                List.of(new AssessmentInput(
                        assId, "CIE-I", "CIE_I", AssessmentCategoryType.FORMATIVE,
                        new BigDecimal("10"), List.of(),
                        List.of(new QuestionInput(qId, null, null, 1, "1a", new BigDecimal("10"),
                                List.of(new QuestionCoMappingInput(UUID.randomUUID(), coId, BigDecimal.ONE)),
                                false)))),
                List.of(new StudentMarkInput(stuId, assId, qId, MarkStatusType.ENTERED, new BigDecimal("8"))),
                List.of(),
                null));

        when(runs.findById(eq(COURSE_ID), any(UUID.class))).thenAnswer(inv -> Optional.of(new CalculationRun(
                inv.getArgument(1), COURSE_ID, POLICY_ID, CalculationRunType.FULL, CalculationRunStatus.SUCCEEDED,
                true, "b".repeat(64), null, ACTOR_ID, CalculationTriggerReason.MANUAL,
                1, null, null, NOW, NOW, Map.of(), NOW, NOW)));

        CalculationRun completed = service.trigger(COURSE_ID, CalculationTriggerReason.MANUAL);
        assertThat(completed.status()).isEqualTo(CalculationRunStatus.SUCCEEDED);

        ArgumentCaptor<CalculationRun> runCaptor = ArgumentCaptor.forClass(CalculationRun.class);
        verify(runs).insertQueued(runCaptor.capture(), eq(ACTOR_ID));
        assertThat(runCaptor.getValue().inputHash()).matches("^[0-9a-f]{64}$");
        assertThat(runCaptor.getValue().studentCount()).isEqualTo(1);
        verify(audit).record(eq(AuditAction.OTHER), eq("calculation_runs"), any(UUID.class),
                eq(null), any(), eq("CALCULATION_RUN_SUCCEEDED"));
    }

    private static CourseCoAttainmentRecord coRow(
            int num, String code, String targetPct, String direct, String gap) {
        return new CourseCoAttainmentRecord(
                UUID.randomUUID(), RUN_ID, POLICY_ID, COURSE_ID, UUID.randomUUID(),
                YEAR_ID, SEM_ID, num, code, new BigDecimal(targetPct),
                new BigDecimal("60.00"), new BigDecimal("2"),
                new BigDecimal("50.00"), new BigDecimal("1"),
                new BigDecimal(direct), null, null, null,
                10, 6, new BigDecimal(gap), Map.of(), NOW, NOW);
    }

    private static CalculationPolicyVersion approvedPolicy() {
        return new CalculationPolicyVersion(
                POLICY_ID, INST_ID, 1, "Default", PolicyStatus.APPROVED,
                new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("90"), new BigDecimal("10"),
                new BigDecimal("60"), new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                PolicyRoundingMode.ROUNDUP, 2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of(), PoPsoCombineRule.SEPARATE, CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(), LocalDate.now().minusDays(1), null, ACTOR_ID, NOW, null, NOW, NOW);
    }
}
