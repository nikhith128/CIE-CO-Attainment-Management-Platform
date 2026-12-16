package com.cie.attainment.attainment.web;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunRepository;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.CalculationRunType;
import com.cie.attainment.calculation.CalculationTriggerReason;
import com.cie.attainment.calculation.CourseCoAttainmentRecord;
import com.cie.attainment.calculation.PoPsoResultRecord;
import com.cie.attainment.calculation.StudentCieResultRecord;
import com.cie.attainment.common.idempotency.IdempotencyRepository;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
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
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(AttainmentWebTest.MockedRepositories.class)
class AttainmentWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID RUN_ID = UUID.randomUUID();
    private static final UUID POLICY_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
    private static final UUID OTHER_FAC_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID PO1_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T06:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary DepartmentRepository departmentRepository() { return mock(DepartmentRepository.class); }
        @Bean @Primary CalculationRunRepository calculationRunRepository() { return mock(CalculationRunRepository.class); }
        @Bean @Primary CalculationResultRepository calculationResultRepository() { return mock(CalculationResultRepository.class); }
        @Bean @Primary CalculationPolicyRepository calculationPolicyRepository() { return mock(CalculationPolicyRepository.class); }
        @Bean @Primary StudentRepository studentRepository() { return mock(StudentRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private CourseRepository courses;
    @Autowired private DepartmentRepository departments;
    @Autowired private CalculationRunRepository runs;
    @Autowired private CalculationResultRepository results;
    @Autowired private CalculationPolicyRepository policies;
    @Autowired private StudentRepository students;

    @MockitoBean private NamedParameterJdbcTemplate jdbcTemplate;
    @MockitoBean private IdempotencyRepository idempotencyRepository;

    @BeforeEach
    void setUp() {
        reset(users, grants, courses, departments, runs, results, policies, students);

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

        when(users.findById(OTHER_FAC_ID)).thenReturn(Optional.of(new UserAccount(
                OTHER_FAC_ID, INST_ID, DEPT_ID, "Other", "other@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(OTHER_FAC_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null)));

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "21CS32", "DSA", new BigDecimal("4.00"), "THEORY", 5, NOW, NOW)));
        when(departments.findById(INST_ID, DEPT_ID)).thenReturn(Optional.of(new Department(
                DEPT_ID, INST_ID, "Computer Science", "CSE", NOW, NOW)));

        CalculationRun run = new CalculationRun(
                RUN_ID, COURSE_ID, POLICY_ID, CalculationRunType.FULL, CalculationRunStatus.SUCCEEDED,
                true, "a".repeat(64), null, FACULTY_ID, CalculationTriggerReason.MANUAL,
                1, null, null, NOW, NOW, Map.of(), NOW, NOW);
        when(runs.findCurrentOrLatestUsable(COURSE_ID)).thenReturn(Optional.of(run));

        when(policies.findById(INST_ID, POLICY_ID)).thenReturn(Optional.of(new CalculationPolicyVersion(
                POLICY_ID, INST_ID, 1, "Provisional v1", PolicyStatus.APPROVED,
                new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("90"), new BigDecimal("10"),
                new BigDecimal("60"), new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                PolicyRoundingMode.ROUNDUP, 2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR, MarkInclusionRule.COUNT_AS_ZERO,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR, MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of(), PoPsoCombineRule.SEPARATE, CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(), LocalDate.now().minusDays(1), null, HOD_ID, NOW, null, NOW, NOW)));
    }

    @Test
    void poAttainmentAndCieSummaryEnforceScopeAndReturnSeparatedResults() {
        when(results.findPoPsoResultsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of(
                new PoPsoResultRecord(UUID.randomUUID(), RUN_ID, POLICY_ID, COURSE_ID, YEAR_ID, SEM_ID,
                        PO1_ID, null, "PO1", "DIRECT",
                        new BigDecimal("3.00"), new BigDecimal("3.00"),
                        new BigDecimal("100.00"), new BigDecimal("3.00"), Map.of(), NOW, NOW, NOW),
                new PoPsoResultRecord(UUID.randomUUID(), RUN_ID, POLICY_ID, COURSE_ID, YEAR_ID, SEM_ID,
                        PO1_ID, null, "PO1", "INDIRECT",
                        new BigDecimal("2.00"), new BigDecimal("3.00"),
                        new BigDecimal("66.67"), new BigDecimal("2.00"), Map.of(), NOW, NOW, NOW)));

        when(results.findStudentCieResultsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of(
                new StudentCieResultRecord(UUID.randomUUID(), RUN_ID, POLICY_ID, UUID.randomUUID(),
                        STUDENT_ID, COURSE_ID, YEAR_ID, SEM_ID, "THEORY",
                        new BigDecimal("44.00"), new BigDecimal("50.00"), true, Map.of(), NOW, NOW, NOW)));
        when(students.findById(INST_ID, STUDENT_ID)).thenReturn(Optional.of(new Student(
                STUDENT_ID, INST_ID, DEPT_ID, null, "1XX24CS001", "Aarav Test", null,
                2024, SEM_ID, StudentStatus.ACTIVE, NOW, NOW)));

        HttpHeaders facHeaders = authHeaders(FACULTY_ID);
        ResponseEntity<JsonNode> poRes = rest.exchange(
                "/api/courses/" + COURSE_ID + "/po-attainment",
                HttpMethod.GET, new HttpEntity<>(facHeaders), JsonNode.class);
        assertThat(poRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(poRes.getBody().path("data").path("directPoResults")).hasSize(1);
        assertThat(poRes.getBody().path("data").path("indirectPoResults")).hasSize(1);
        assertThat(poRes.getBody().path("data").path("provisional").asBoolean()).isTrue();

        ResponseEntity<JsonNode> cieRes = rest.exchange(
                "/api/courses/" + COURSE_ID + "/cie-summary",
                HttpMethod.GET, new HttpEntity<>(facHeaders), JsonNode.class);
        assertThat(cieRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cieRes.getBody().path("data").path("eligibleCount").asInt()).isEqualTo(1);
        assertThat(cieRes.getBody().path("data").path("students").get(0).path("usn").asText()).isEqualTo("1XX24CS001");

        // IDOR check: faculty assigned to a different course gets 403
        ResponseEntity<JsonNode> forbidden = rest.exchange(
                "/api/courses/" + COURSE_ID + "/po-attainment",
                HttpMethod.GET, new HttpEntity<>(authHeaders(OTHER_FAC_ID)), JsonNode.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void departmentAttainmentSummaryRequiresHodDepartmentScope() {
        when(courses.findPage(org.mockito.ArgumentMatchers.eq(INST_ID), org.mockito.ArgumentMatchers.eq(DEPT_ID), org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new Course(
                        COURSE_ID, DEPT_ID, "21CS32", "DSA", new BigDecimal("4.00"), "THEORY", 5, NOW, NOW))));
        when(results.findCoAttainmentsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of(
                new CourseCoAttainmentRecord(UUID.randomUUID(), RUN_ID, POLICY_ID, COURSE_ID, UUID.randomUUID(),
                        YEAR_ID, SEM_ID, 1, "CO1", new BigDecimal("60"),
                        new BigDecimal("80"), new BigDecimal("3"), new BigDecimal("70"), new BigDecimal("3"),
                        new BigDecimal("3.00"), new BigDecimal("80"), new BigDecimal("3"), null,
                        10, 8, BigDecimal.ZERO, Map.of(), NOW, NOW)));
        when(results.findPoPsoResultsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of());

        ResponseEntity<JsonNode> denied = rest.exchange(
                "/api/departments/" + DEPT_ID + "/attainment-summary",
                HttpMethod.GET, new HttpEntity<>(authHeaders(FACULTY_ID)), JsonNode.class);
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<JsonNode> hodOk = rest.exchange(
                "/api/departments/" + DEPT_ID + "/attainment-summary",
                HttpMethod.GET, new HttpEntity<>(authHeaders(HOD_ID)), JsonNode.class);
        assertThat(hodOk.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(hodOk.getBody().path("data").path("calculatedCourses").asInt()).isEqualTo(1);
        assertThat(hodOk.getBody().path("data").path("departmentAverageDirect").decimalValue())
                .isEqualByComparingTo("3.00");
    }

    private HttpHeaders authHeaders(UUID userId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokenService.issue(userId, INST_ID).value());
        return headers;
    }
}
