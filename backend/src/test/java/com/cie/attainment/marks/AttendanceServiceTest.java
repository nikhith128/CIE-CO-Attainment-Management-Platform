package com.cie.attainment.marks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.RolePermissionCatalog;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.marks.AttendanceService.AttendanceItemCommand;
import com.cie.attainment.marks.AttendanceService.AttendanceView;
import com.cie.attainment.marks.AttendanceService.SaveAttendanceCommand;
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
class AttendanceServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID STU_1 = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @Mock private AttendanceRepository attendance;
    @Mock private CourseRepository courses;
    @Mock private AcademicYearRepository academicYears;
    @Mock private SemesterRepository semesters;
    @Mock private AssessmentRepository assessments;
    @Mock private EnrollmentRepository enrollments;
    @Mock private CalculationStalenessRepository staleness;
    @Mock private AuditService audit;

    private AttendanceService service;

    @BeforeEach
    void setUp() {
        service = new AttendanceService(
                attendance,
                courses,
                academicYears,
                semesters,
                assessments,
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

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(
                new Course(COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.0"), "THEORY", 6, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(
                new AcademicYear(YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30), AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(
                new Semester(SEM_ID, YEAR_ID, 3, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31), NOW, NOW)));
        when(enrollments.findCourseRoster(
                eq(INST_ID), eq(COURSE_ID), eq(YEAR_ID), eq(SEM_ID), eq(null), eq(EnrollmentStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(List.of(
                        new CourseEnrollment(UUID.randomUUID(), STU_1, "1BM24CS001", "Asha", StudentStatus.ACTIVE, DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, null, LocalDate.of(2026, 8, 1), EnrollmentStatus.ACTIVE, NOW, NOW))));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void derivesAttendancePercentServerSideAndRejectsAttendedAboveConducted() {
        when(attendance.currentRevision(COURSE_ID, YEAR_ID, SEM_ID, null)).thenReturn(0L, 10L);
        when(staleness.markCourseRunsStale(COURSE_ID, FACULTY_ID)).thenReturn(1);

        AttendanceView saved = service.saveAttendance(
                COURSE_ID,
                new SaveAttendanceCommand(
                        YEAR_ID,
                        SEM_ID,
                        null,
                        0L,
                        List.of(new AttendanceItemCommand(STU_1, 40, 36, EntrySource.MANUAL))),
                null);

        assertThat(saved.calculationStale()).isTrue();
        assertThat(saved.records()).hasSize(1);
        assertThat(saved.records().get(0).attendancePercent()).isEqualByComparingTo("90.00");
        verify(attendance).upsert(any(), eq(FACULTY_ID));

        assertThatThrownBy(() -> service.saveAttendance(
                COURSE_ID,
                new SaveAttendanceCommand(
                        YEAR_ID,
                        SEM_ID,
                        null,
                        10L,
                        List.of(new AttendanceItemCommand(STU_1, 40, 41, EntrySource.MANUAL))),
                null))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.ATTENDANCE_INVALID_COUNT));
    }
}
