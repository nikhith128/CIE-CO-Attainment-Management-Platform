package com.cie.attainment.survey.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import com.cie.attainment.survey.SurveyAnonymityMode;
import com.cie.attainment.survey.SurveyQuestion;
import com.cie.attainment.survey.SurveyQuestionType;
import com.cie.attainment.survey.SurveyRepository;
import com.cie.attainment.survey.SurveyStatus;
import com.cie.attainment.survey.SurveyTemplate;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(SurveyWebTest.MockedRepositories.class)
class SurveyWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID SURVEY_ID = UUID.randomUUID();
    private static final UUID Q1_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID STUDENT_USER_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T05:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary SurveyRepository surveyRepository() { return mock(SurveyRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary CourseOutcomeRepository courseOutcomeRepository() { return mock(CourseOutcomeRepository.class); }
        @Bean @Primary AcademicYearRepository academicYearRepository() { return mock(AcademicYearRepository.class); }
        @Bean @Primary SemesterRepository semesterRepository() { return mock(SemesterRepository.class); }
        @Bean @Primary StudentRepository studentRepository() { return mock(StudentRepository.class); }
        @Bean @Primary EnrollmentRepository enrollmentRepository() { return mock(EnrollmentRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private SurveyRepository surveys;
    @Autowired private CourseRepository courses;
    @Autowired private AcademicYearRepository academicYears;
    @Autowired private SemesterRepository semesters;
    @Autowired private StudentRepository students;
    @Autowired private EnrollmentRepository enrollments;

    @MockitoBean private NamedParameterJdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        reset(users, grants, surveys, courses, academicYears, semesters, students, enrollments);

        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "fac@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));

        when(users.findById(STUDENT_USER_ID)).thenReturn(Optional.of(new UserAccount(
                STUDENT_USER_ID, INST_ID, DEPT_ID, "Student", "stu@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(STUDENT_USER_ID)).thenReturn(List.of(
                new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null)));

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(new AcademicYear(
                YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30),
                AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(new Semester(
                SEM_ID, YEAR_ID, 3, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31), NOW, NOW)));
        when(students.findByUserId(INST_ID, STUDENT_USER_ID)).thenReturn(Optional.of(new Student(
                STUDENT_ID, INST_ID, DEPT_ID, STUDENT_USER_ID, "1BM24CS001", "Student", "stu@college.edu",
                2024, SEM_ID, StudentStatus.ACTIVE, NOW, NOW)));
        when(enrollments.existsEnrollment(STUDENT_ID, COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(true);
    }

    @Test
    void createPublishStudentSubmitAndAnalyticsFlow() {
        HttpHeaders facHeaders = authHeaders(FACULTY_ID);
        facHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<JsonNode> created = rest.exchange(
                "/api/courses/" + COURSE_ID + "/surveys",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "academicYearId", YEAR_ID,
                        "semesterId", SEM_ID,
                        "name", "OOPJ End Survey",
                        "anonymityMode", "ANONYMOUS",
                        "questions", List.of(Map.of(
                                "sequenceNo", 1,
                                "questionText", "Rate CO1",
                                "questionType", "RATING"))), facHeaders),
                JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().path("data").path("status").asText()).isEqualTo("DRAFT");

        SurveyTemplate published = new SurveyTemplate(
                SURVEY_ID, INST_ID, null, COURSE_ID, YEAR_ID, SEM_ID, null,
                "OOPJ End Survey", null, 1, SurveyStatus.PUBLISHED, SurveyAnonymityMode.ANONYMOUS,
                List.of(), Instant.now().minusSeconds(600), Instant.now().plusSeconds(3600),
                false, NOW, NOW);
        SurveyQuestion q1 = new SurveyQuestion(
                Q1_ID, SURVEY_ID, 1, "Rate CO1", SurveyQuestionType.RATING,
                null, null, true, null, true, NOW, NOW);
        when(surveys.findById(INST_ID, SURVEY_ID)).thenReturn(Optional.of(published));
        when(surveys.findQuestions(SURVEY_ID)).thenReturn(List.of(q1));
        when(surveys.hasRespondentSubmitted(SURVEY_ID, STUDENT_ID)).thenReturn(false);

        HttpHeaders stuHeaders = authHeaders(STUDENT_USER_ID);
        stuHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<JsonNode> submitted = rest.exchange(
                "/api/surveys/" + SURVEY_ID + "/responses",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("answers", List.of(Map.of("questionId", Q1_ID, "ratingValue", 3))), stuHeaders),
                JsonNode.class);
        assertThat(submitted.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(submitted.getBody().path("data").path("submitted").asBoolean()).isTrue();
        assertThat(submitted.getBody().path("data").path("answers")).isEmpty();

        // Student cannot read analytics
        ResponseEntity<JsonNode> stuAnalytics = rest.exchange(
                "/api/surveys/" + SURVEY_ID + "/analytics",
                HttpMethod.GET,
                new HttpEntity<>(stuHeaders),
                JsonNode.class);
        assertThat(stuAnalytics.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Faculty gets raw distribution + [PROVISIONAL] indirect computation (100% response >= 50%)
        when(surveys.countRespondents(SURVEY_ID)).thenReturn(1L);
        when(enrollments.findEnrolledStudentIds(COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(Set.of(STUDENT_ID));
        when(surveys.countRatingDistribution(SURVEY_ID)).thenReturn(Map.of(Q1_ID, Map.of(3, 1L)));

        ResponseEntity<JsonNode> analytics = rest.exchange(
                "/api/surveys/" + SURVEY_ID + "/analytics",
                HttpMethod.GET,
                new HttpEntity<>(facHeaders),
                JsonNode.class);
        assertThat(analytics.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(analytics.getBody().path("data").path("indirectAttainmentStatus").asText())
                .isEqualTo("PROVISIONAL_COMPUTED");
        assertThat(analytics.getBody().path("data").path("indirectPercent").decimalValue())
                .isEqualByComparingTo("75.00");
        assertThat(analytics.getBody().path("data").path("indirectLevel").decimalValue())
                .isEqualByComparingTo("3");
    }

    private HttpHeaders authHeaders(UUID userId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokenService.issue(userId, INST_ID).value());
        return headers;
    }
}
