package com.cie.attainment.marks.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.common.idempotency.IdempotencyRepository;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.marks.AttendanceRepository;
import com.cie.attainment.marks.StudentMarkRepository;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.StudentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** HTTP integration coverage for marks grid (`GET/PUT/PATCH`) and attendance endpoints. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(MarksAndAttendanceWebTest.MockedRepositories.class)
class MarksAndAttendanceWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID STUDENT_1 = UUID.randomUUID();
    private static final UUID QUESTION_1 = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary StudentMarkRepository studentMarkRepository() { return mock(StudentMarkRepository.class); }
        @Bean @Primary AttendanceRepository attendanceRepository() { return mock(AttendanceRepository.class); }
        @Bean @Primary AssessmentRepository assessmentRepository() { return mock(AssessmentRepository.class); }
        @Bean @Primary AssessmentQuestionRepository assessmentQuestionRepository() { return mock(AssessmentQuestionRepository.class); }
        @Bean @Primary EnrollmentRepository enrollmentRepository() { return mock(EnrollmentRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary AcademicYearRepository academicYearRepository() { return mock(AcademicYearRepository.class); }
        @Bean @Primary SemesterRepository semesterRepository() { return mock(SemesterRepository.class); }
        @Bean @Primary CalculationStalenessRepository calculationStalenessRepository() { return mock(CalculationStalenessRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private StudentMarkRepository studentMarks;
    @Autowired private AttendanceRepository attendance;
    @Autowired private AssessmentRepository assessments;
    @Autowired private AssessmentQuestionRepository questions;
    @Autowired private EnrollmentRepository enrollments;
    @Autowired private CourseRepository courses;
    @Autowired private AcademicYearRepository academicYears;
    @Autowired private SemesterRepository semesters;
    @Autowired private CalculationStalenessRepository staleness;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @MockitoBean
    private IdempotencyRepository idempotencyRepository;

    private String facultyToken;

    @BeforeEach
    void setUp() {
        reset(users, grants, studentMarks, attendance, assessments, questions, enrollments,
                courses, academicYears, semesters, staleness);

        UserAccount fac = new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "fac@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null);
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(fac));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));
        facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(
                new Course(COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.0"), "THEORY", 6, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(
                new AcademicYear(YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30), AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(
                new Semester(SEM_ID, YEAR_ID, 3, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31), NOW, NOW)));
        when(assessments.findById(INST_ID, ASSESSMENT_ID)).thenReturn(Optional.of(
                new Assessment(ASSESSMENT_ID, COURSE_ID, DEPT_ID, YEAR_ID, SEM_ID, null, null, null,
                        "CIE_I", AssessmentCategory.FORMATIVE, "CIE-I", null, null,
                        AssessmentStatus.PUBLISHED, new BigDecimal("50"), null, "{}", null, NOW, NOW, NOW)));
        when(questions.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(
                new AssessmentQuestion(QUESTION_1, ASSESSMENT_ID, null, null, 1, "1a", 1, "a", null, new BigDecimal("8.00"), NOW, NOW)));
        when(enrollments.findCourseRoster(
                eq(INST_ID), eq(COURSE_ID), eq(YEAR_ID), eq(SEM_ID), eq(null), eq(EnrollmentStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(List.of(
                        new CourseEnrollment(UUID.randomUUID(), STUDENT_1, "1BM24CS001", "Asha", StudentStatus.ACTIVE,
                                DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, null, LocalDate.of(2026, 8, 1), EnrollmentStatus.ACTIVE, NOW, NOW))));
    }

    @Test
    void getsMarksGridAndSavesViaPutWithExplicitZero() {
        when(studentMarks.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());
        when(studentMarks.currentRevision(ASSESSMENT_ID)).thenReturn(0L, 0L, 12L);
        when(staleness.markCourseRunsStale(COURSE_ID, FACULTY_ID)).thenReturn(1);
        when(idempotencyRepository.tryStart(any(), any(), any())).thenReturn(true);

        ResponseEntity<JsonNode> gridResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/marks",
                HttpMethod.GET,
                new HttpEntity<>(headers(facultyToken)),
                JsonNode.class);
        assertThat(gridResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(gridResp.getBody().path("data").path("marks").get(0).path("status").asText())
                .isEqualTo("NOT_ENTERED");

        Map<String, Object> body = Map.of(
                "version", 0,
                "marks", List.of(Map.of(
                        "studentId", STUDENT_1,
                        "questionId", QUESTION_1,
                        "obtainedMarks", 0,
                        "status", "ENTERED")));

        HttpHeaders putHeaders = headers(facultyToken);
        putHeaders.set("Idempotency-Key", UUID.randomUUID().toString());
        ResponseEntity<JsonNode> putResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/marks",
                HttpMethod.PUT,
                new HttpEntity<>(body, putHeaders),
                JsonNode.class);
        assertThat(putResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(putResp.getBody().path("data").path("saved").asInt()).isEqualTo(1);
        assertThat(putResp.getBody().path("data").path("calculationStale").asBoolean()).isTrue();
    }

    @Test
    void readsAndSavesAttendanceWithServerDerivedPercent() {
        when(attendance.findByCourseOffering(INST_ID, COURSE_ID, YEAR_ID, SEM_ID, null)).thenReturn(List.of());
        when(attendance.currentRevision(COURSE_ID, YEAR_ID, SEM_ID, null)).thenReturn(0L, 0L, 15L);

        ResponseEntity<JsonNode> getResp = rest.exchange(
                "/api/courses/" + COURSE_ID + "/attendance?academicYearId=" + YEAR_ID + "&semesterId=" + SEM_ID,
                HttpMethod.GET,
                new HttpEntity<>(headers(facultyToken)),
                JsonNode.class);
        assertThat(getResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getResp.getBody().path("data").path("records")).hasSize(1);

        Map<String, Object> saveBody = Map.of(
                "academicYearId", YEAR_ID,
                "semesterId", SEM_ID,
                "version", 0,
                "records", List.of(Map.of(
                        "studentId", STUDENT_1,
                        "classesConducted", 40,
                        "classesAttended", 36)));
        ResponseEntity<JsonNode> putResp = rest.exchange(
                "/api/courses/" + COURSE_ID + "/attendance",
                HttpMethod.PUT,
                new HttpEntity<>(saveBody, headers(facultyToken)),
                JsonNode.class);
        assertThat(putResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(putResp.getBody().path("data").path("records").get(0).path("attendancePercent").decimalValue())
                .isEqualByComparingTo("90.00");
    }

    private HttpHeaders headers(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }
}
