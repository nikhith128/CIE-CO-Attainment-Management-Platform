package com.cie.attainment.marks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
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
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.marks.MarksService.MarkCellCommand;
import com.cie.attainment.marks.MarksService.SaveMarksCommand;
import com.cie.attainment.marks.MarksService.SaveMarksResult;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.StudentStatus;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class MarksServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID STU_1 = UUID.randomUUID();
    private static final UUID STU_2 = UUID.randomUUID();
    private static final UUID Q1 = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @Mock private StudentMarkRepository studentMarks;
    @Mock private AssessmentRepository assessments;
    @Mock private AssessmentQuestionRepository questions;
    @Mock private EnrollmentRepository enrollments;
    @Mock private CalculationStalenessRepository staleness;
    @Mock private AuditService audit;

    private MarksService service;

    @BeforeEach
    void setUp() {
        service = new MarksService(
                studentMarks,
                assessments,
                questions,
                enrollments,
                staleness,
                new AuthorizationService(),
                audit,
                Clock.fixed(NOW, ZoneOffset.UTC));

        List<UserRoleGrant> grantList = List.of(new UserRoleGrant(
                RoleCode.COURSE_FACULTY.name(), ScopeType.COURSE, null, COURSE_ID, null));
        JwtPrincipal principal = new JwtPrincipal(
                FACULTY_ID,
                INST_ID,
                UUID.randomUUID(),
                NOW.plusSeconds(3600),
                grantList,
                RolePermissionCatalog.effectivePermissions(grantList));
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(principal, null));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void savesZeroAndAbsentDistinctlyFlagsStaleAndAudits() {
        stubAssessmentAndRoster(AssessmentStatus.PUBLISHED);
        when(studentMarks.currentRevision(ASSESSMENT_ID)).thenReturn(0L, 42L);
        when(staleness.markCourseRunsStale(COURSE_ID, FACULTY_ID)).thenReturn(1);

        SaveMarksResult result = service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(
                        0L,
                        List.of(
                                new MarkCellCommand(STU_1, Q1, BigDecimal.ZERO, MarkStatus.ENTERED, EntrySource.MANUAL, null),
                                new MarkCellCommand(STU_2, Q1, null, MarkStatus.ABSENT, EntrySource.MANUAL, null))),
                null,
                false);

        assertThat(result.saved()).isEqualTo(2);
        assertThat(result.version()).isEqualTo(42L);
        assertThat(result.calculationStale()).isTrue();
        verify(studentMarks, times(2)).upsert(any(), eq(FACULTY_ID));
        verify(audit).record(eq(AuditAction.MARKS_UPDATED), eq("student_marks"), eq(ASSESSMENT_ID), any(), any(), eq("MARKS_BULK_SAVED"));
    }

    @Test
    void validatesExceedsMaxNegativeStatusConflictsAndConcurrency() {
        stubAssessmentAndRoster(AssessmentStatus.PUBLISHED);
        when(studentMarks.currentRevision(ASSESSMENT_ID)).thenReturn(5L);

        // Concurrent modification -> 409 CONFLICT
        assertThatThrownBy(() -> service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(4L, List.of()),
                null,
                true))
                .isInstanceOf(ConflictException.class);

        // Marks exceeds max -> 422 MARKS_EXCEEDS_MAX
        assertThatThrownBy(() -> service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(5L, List.of(
                        new MarkCellCommand(STU_1, Q1, new BigDecimal("10.01"), MarkStatus.ENTERED, null, null))),
                null,
                true))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.MARKS_EXCEEDS_MAX));

        // Negative marks -> 400 MARKS_NEGATIVE
        assertThatThrownBy(() -> service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(5L, List.of(
                        new MarkCellCommand(STU_1, Q1, new BigDecimal("-1"), MarkStatus.ENTERED, null, null))),
                null,
                true))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.MARKS_NEGATIVE));

        // ABSENT with numeric value -> 400 MARKS_INVALID_STATUS
        assertThatThrownBy(() -> service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(5L, List.of(
                        new MarkCellCommand(STU_1, Q1, new BigDecimal("5"), MarkStatus.ABSENT, null, null))),
                null,
                true))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.MARKS_INVALID_STATUS));

        // Duplicate cell in request -> 400 MARKS_DUPLICATE_CELL
        assertThatThrownBy(() -> service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(5L, List.of(
                        new MarkCellCommand(STU_1, Q1, new BigDecimal("5"), MarkStatus.ENTERED, null, null),
                        new MarkCellCommand(STU_1, Q1, new BigDecimal("6"), MarkStatus.ENTERED, null, null))),
                null,
                false))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.MARKS_DUPLICATE_CELL));
    }

    @Test
    void rejectsSavingMarksOnLockedAssessment() {
        when(assessments.findById(INST_ID, ASSESSMENT_ID))
                .thenReturn(Optional.of(assessment(AssessmentStatus.LOCKED)));

        assertThatThrownBy(() -> service.saveMarks(
                ASSESSMENT_ID,
                new SaveMarksCommand(null, List.of()),
                null,
                false))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.ASSESSMENT_LOCKED));
    }

    private void stubAssessmentAndRoster(AssessmentStatus status) {
        when(assessments.findById(INST_ID, ASSESSMENT_ID))
                .thenReturn(Optional.of(assessment(status)));
        when(questions.findByAssessmentId(ASSESSMENT_ID))
                .thenReturn(List.of(new AssessmentQuestion(
                        Q1, ASSESSMENT_ID, null, null, 1, "1a", 1, "a", null, new BigDecimal("10.00"), NOW, NOW)));
        when(enrollments.findCourseRoster(
                eq(INST_ID), eq(COURSE_ID), eq(YEAR_ID), eq(SEM_ID), eq(null), eq(EnrollmentStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(List.of(
                        new CourseEnrollment(UUID.randomUUID(), STU_1, "1BM24CS001", "Asha", StudentStatus.ACTIVE, DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, null, LocalDate.of(2026, 8, 1), EnrollmentStatus.ACTIVE, NOW, NOW),
                        new CourseEnrollment(UUID.randomUUID(), STU_2, "1BM24CS002", "Bala", StudentStatus.ACTIVE, DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, null, LocalDate.of(2026, 8, 1), EnrollmentStatus.ACTIVE, NOW, NOW))));
    }

    private Assessment assessment(AssessmentStatus status) {
        return new Assessment(
                ASSESSMENT_ID, COURSE_ID, DEPT_ID, YEAR_ID, SEM_ID, null, null, null,
                "CIE_I", AssessmentCategory.FORMATIVE, "CIE-I", null, null, status,
                new BigDecimal("50"), null, "{}", status == AssessmentStatus.LOCKED ? NOW : null, NOW, NOW, NOW);
    }
}
