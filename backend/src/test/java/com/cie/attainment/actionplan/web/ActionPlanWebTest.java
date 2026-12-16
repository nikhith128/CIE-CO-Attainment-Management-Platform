package com.cie.attainment.actionplan.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.cie.attainment.actionplan.ActionPlan;
import com.cie.attainment.actionplan.ActionPlanRepository;
import com.cie.attainment.actionplan.ActionPlanStatus;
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
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.notification.NotificationRepository;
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
@Import(ActionPlanWebTest.MockedRepositories.class)
class ActionPlanWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID OTHER_DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T04:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary ActionPlanRepository actionPlanRepository() { return mock(ActionPlanRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary AcademicYearRepository academicYearRepository() { return mock(AcademicYearRepository.class); }
        @Bean @Primary NotificationRepository notificationRepository() { return mock(NotificationRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private ActionPlanRepository plans;
    @Autowired private CourseRepository courses;
    @Autowired private AcademicYearRepository academicYears;

    @MockitoBean private NamedParameterJdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        reset(users, grants, plans, courses, academicYears);

        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "fac@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));

        when(users.findById(HOD_ID)).thenReturn(Optional.of(new UserAccount(
                HOD_ID, INST_ID, DEPT_ID, "HOD", "hod@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(HOD_ID)).thenReturn(List.of(
                new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPT_ID, null, null)));

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(new AcademicYear(
                YEAR_ID, INST_ID, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30),
                AcademicYearStatus.ACTIVE, NOW, NOW)));
    }

    @Test
    void createSubmitAndHodReviewEnforcesScopeAndSeparationOfDuties() {
        HttpHeaders facHeaders = authHeaders(FACULTY_ID);
        facHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<JsonNode> created = rest.exchange(
                "/api/courses/" + COURSE_ID + "/action-plans",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "academicYearId", YEAR_ID,
                        "title", "Bridge CO3 gap",
                        "targetValue", 60,
                        "attainedValue", 48,
                        "observation", "Students missed recursion problems",
                        "aiGenerated", false), facHeaders),
                JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().path("data").path("status").asText()).isEqualTo("DRAFT");
        assertThat(created.getBody().path("data").path("gapValue").asDouble()).isEqualTo(12.0);

        ActionPlan submittedPlan = new ActionPlan(
                PLAN_ID, INST_ID, DEPT_ID, COURSE_ID, YEAR_ID, null, null, null, null, null,
                "Bridge CO3 gap", new BigDecimal("60.00"), new BigDecimal("48.00"), new BigDecimal("12.00"),
                "Students missed recursion problems", ActionPlanStatus.SUBMITTED, FACULTY_ID,
                null, null, null, false, null, null, NOW, NOW);
        when(plans.findById(INST_ID, PLAN_ID)).thenReturn(Optional.of(submittedPlan));
        when(plans.findActions(PLAN_ID)).thenReturn(List.of());

        // Faculty cannot call HOD review endpoint
        ResponseEntity<JsonNode> facReview = rest.exchange(
                "/api/action-plans/" + PLAN_ID + "/review",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("decision", "APPROVED", "comments", "Self approve"), facHeaders),
                JsonNode.class);
        assertThat(facReview.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // HOD in same department can return with comments
        HttpHeaders hodHeaders = authHeaders(HOD_ID);
        hodHeaders.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> hodReturn = rest.exchange(
                "/api/action-plans/" + PLAN_ID + "/review",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("decision", "RETURNED", "comments", "Add due dates"), hodHeaders),
                JsonNode.class);
        assertThat(hodReturn.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(hodReturn.getBody().path("data").path("status").asText()).isEqualTo("REVISION_REQUESTED");

        // Cross-department access denied (IDOR check)
        ActionPlan otherDeptPlan = new ActionPlan(
                PLAN_ID, INST_ID, OTHER_DEPT_ID, UUID.randomUUID(), YEAR_ID, null, null, null, null, null,
                "Other dept", null, null, null, "Obs", ActionPlanStatus.SUBMITTED, FACULTY_ID,
                null, null, null, false, null, null, NOW, NOW);
        when(plans.findById(INST_ID, PLAN_ID)).thenReturn(Optional.of(otherDeptPlan));
        ResponseEntity<JsonNode> crossDept = rest.exchange(
                "/api/action-plans/" + PLAN_ID + "/review",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("decision", "APPROVED", "comments", "Cross dept"), hodHeaders),
                JsonNode.class);
        assertThat(crossDept.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private HttpHeaders authHeaders(UUID userId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokenService.issue(userId, INST_ID).value());
        return headers;
    }
}
