package com.cie.attainment.assessment.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.assessment.AssessmentTemplate;
import com.cie.attainment.assessment.AssessmentTemplateRepository;
import com.cie.attainment.assessment.QuestionChoiceGroupRepository;
import com.cie.attainment.assessment.QuestionCoMapping;
import com.cie.attainment.assessment.QuestionCoMappingRepository;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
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

/** HTTP integration coverage for assessments, templates, questions, mappings, and lifecycle. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(AssessmentWebTest.MockedRepositories.class)
class AssessmentWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID OTHER_FACULTY_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @TestConfiguration
    static class MockedRepositories {

        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary AssessmentTemplateRepository assessmentTemplateRepository() { return mock(AssessmentTemplateRepository.class); }
        @Bean @Primary AssessmentRepository assessmentRepository() { return mock(AssessmentRepository.class); }
        @Bean @Primary QuestionChoiceGroupRepository questionChoiceGroupRepository() { return mock(QuestionChoiceGroupRepository.class); }
        @Bean @Primary AssessmentQuestionRepository assessmentQuestionRepository() { return mock(AssessmentQuestionRepository.class); }
        @Bean @Primary QuestionCoMappingRepository questionCoMappingRepository() { return mock(QuestionCoMappingRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary CourseOutcomeRepository courseOutcomeRepository() { return mock(CourseOutcomeRepository.class); }
        @Bean @Primary AcademicYearRepository academicYearRepository() { return mock(AcademicYearRepository.class); }
        @Bean @Primary SemesterRepository semesterRepository() { return mock(SemesterRepository.class); }
        @Bean @Primary CalculationStalenessRepository calculationStalenessRepository() { return mock(CalculationStalenessRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private AssessmentTemplateRepository templates;
    @Autowired private AssessmentRepository assessments;
    @Autowired private QuestionChoiceGroupRepository choiceGroups;
    @Autowired private AssessmentQuestionRepository questions;
    @Autowired private QuestionCoMappingRepository coMappings;
    @Autowired private CourseRepository courses;
    @Autowired private CourseOutcomeRepository outcomes;
    @Autowired private AcademicYearRepository academicYears;
    @Autowired private SemesterRepository semesters;
    @Autowired private CalculationStalenessRepository staleness;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private String facultyToken;
    private String otherFacultyToken;
    private String hodToken;

    @BeforeEach
    void setUp() {
        reset(users, grants, templates, assessments, choiceGroups, questions, coMappings,
                courses, outcomes, academicYears, semesters, staleness);

        facultyToken = registerUser(FACULTY_ID, "fac@college.edu",
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null));
        otherFacultyToken = registerUser(OTHER_FACULTY_ID, "other@college.edu",
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null));
        hodToken = registerUser(HOD_ID, "hod@college.edu",
                new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPT_ID, null, null));

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(
                new Course(COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.0"), "THEORY", 6, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(
                new AcademicYear(YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30), AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(
                new Semester(SEM_ID, YEAR_ID, 3, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31), NOW, NOW)));
    }

    @Test
    void listsTemplatesAndEnforcesCourseScopeOnCreateAssessment() {
        AssessmentTemplate tpl = new AssessmentTemplate(
                UUID.randomUUID(), null, null, "CIE-I standard", "CIE_I",
                AssessmentCategory.FORMATIVE, 1, new BigDecimal("50"), null,
                "{\"groups\":[]}", LocalDate.of(2000, 1, 1), null, NOW, NOW);
        when(templates.findVisible(eq(INST_ID), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(tpl)));

        ResponseEntity<JsonNode> listResp = rest.exchange(
                "/api/assessment-templates",
                HttpMethod.GET,
                new HttpEntity<>(headers(facultyToken)),
                JsonNode.class);
        assertThat(listResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listResp.getBody().path("data")).hasSize(1);

        Map<String, Object> body = Map.of(
                "academicYearId", YEAR_ID,
                "semesterId", SEM_ID,
                "assessmentType", "CIE_I",
                "assessmentName", "CIE-I Test",
                "maxMarks", 50);

        ResponseEntity<JsonNode> idorResp = rest.exchange(
                "/api/courses/" + COURSE_ID + "/assessments",
                HttpMethod.POST,
                new HttpEntity<>(body, headers(otherFacultyToken)),
                JsonNode.class);
        assertThat(idorResp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<JsonNode> okResp = rest.exchange(
                "/api/courses/" + COURSE_ID + "/assessments",
                HttpMethod.POST,
                new HttpEntity<>(body, headers(facultyToken)),
                JsonNode.class);
        assertThat(okResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(okResp.getBody().path("data").path("assessment").path("status").asText())
                .isEqualTo("DRAFT");
    }

    @Test
    void supportsSaveCoMappingsAndLifecycleLockUnlock() {
        UUID qId = UUID.randomUUID();
        UUID coId = UUID.randomUUID();
        Assessment published = new Assessment(
                ASSESSMENT_ID, COURSE_ID, DEPT_ID, YEAR_ID, SEM_ID, null, null, null,
                "CIE_I", AssessmentCategory.FORMATIVE, "CIE-I", null, null,
                AssessmentStatus.PUBLISHED, new BigDecimal("50"), null, "{}", null, NOW, NOW, NOW);
        Assessment locked = new Assessment(
                ASSESSMENT_ID, COURSE_ID, DEPT_ID, YEAR_ID, SEM_ID, null, null, null,
                "CIE_I", AssessmentCategory.FORMATIVE, "CIE-I", null, null,
                AssessmentStatus.LOCKED, new BigDecimal("50"), null, "{}", NOW, NOW, NOW, NOW);

        when(assessments.findById(INST_ID, ASSESSMENT_ID)).thenReturn(Optional.of(published));
        when(questions.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(
                new AssessmentQuestion(qId, ASSESSMENT_ID, null, null, 1, "1a", 1, "a", null, new BigDecimal("10"), NOW, NOW)));
        when(outcomes.findAllByCourse(INST_ID, COURSE_ID)).thenReturn(List.of(
                new CourseOutcome(coId, COURSE_ID, 1, "CO1", "Explain OOP", new BigDecimal("60"), NOW, NOW)));
        when(coMappings.findActiveByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());

        ResponseEntity<JsonNode> mappingResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/co-mappings",
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("mappings", List.of(Map.of(
                        "questionId", qId,
                        "courseOutcomeId", coId,
                        "mappingWeight", 1.0))), headers(facultyToken)),
                JsonNode.class);
        assertThat(mappingResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mappingResp.getBody().path("data").path("coverage").path("mappedQuestionCount").asInt())
                .isEqualTo(1);

        // Lock by HOD
        when(coMappings.findActiveByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(
                new QuestionCoMapping(UUID.randomUUID(), qId, "1a", coId, "CO1", BigDecimal.ONE, 1, null, NOW, null, null, NOW, NOW)));
        ResponseEntity<JsonNode> lockResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/lock",
                HttpMethod.POST,
                new HttpEntity<>(headers(hodToken)),
                JsonNode.class);
        assertThat(lockResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(lockResp.getBody().path("data").path("status").asText()).isEqualTo("LOCKED");

        // Unlock requires reason + HOD/Admin
        when(assessments.findById(INST_ID, ASSESSMENT_ID)).thenReturn(Optional.of(locked));
        ResponseEntity<JsonNode> unlockResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/unlock",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("reason", "Typo in Q1a"), headers(hodToken)),
                JsonNode.class);
        assertThat(unlockResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(unlockResp.getBody().path("data").path("status").asText()).isEqualTo("PUBLISHED");
        verify(assessments).updateStatus(eq(ASSESSMENT_ID), eq(AssessmentStatus.PUBLISHED), any(), eq(null), eq(HOD_ID));
    }

    private String registerUser(UUID userId, String email, UserRoleGrant grant) {
        UserAccount account = new UserAccount(
                userId, INST_ID, DEPT_ID, "User", email, null, UserStatus.ACTIVE, false, NOW, null);
        when(users.findById(userId)).thenReturn(Optional.of(account));
        when(grants.findActiveGrants(userId)).thenReturn(List.of(grant));
        return tokenService.issue(userId, INST_ID).value();
    }

    private HttpHeaders headers(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }
}
