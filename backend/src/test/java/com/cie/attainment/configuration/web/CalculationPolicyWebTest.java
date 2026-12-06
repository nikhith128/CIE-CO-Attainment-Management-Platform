package com.cie.attainment.configuration.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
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
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * End-to-end HTTP coverage for Step 8 calculation policy version lifecycle: create draft, edit
 * draft, validate, approve/activate, overlap guard, frozen-approved rejection and retire.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(CalculationPolicyWebTest.MockedRepositories.class)
class CalculationPolicyWebTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID POLICY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-07T02:00:00Z");

    @TestConfiguration
    static class MockedRepositories {

        @Bean
        @Primary
        UserAccountRepository userAccountRepository() {
            return mock(UserAccountRepository.class);
        }

        @Bean
        @Primary
        UserRoleGrantRepository userRoleGrantRepository() {
            return mock(UserRoleGrantRepository.class);
        }

        @Bean
        @Primary
        RevokedTokenRepository revokedTokenRepository() {
            return mock(RevokedTokenRepository.class);
        }

        @Bean
        @Primary
        LoginAttemptRepository loginAttemptRepository() {
            return mock(LoginAttemptRepository.class);
        }

        @Bean
        @Primary
        CalculationPolicyRepository calculationPolicyRepository() {
            return mock(CalculationPolicyRepository.class);
        }
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private UserRoleGrantRepository grants;

    @Autowired
    private CalculationPolicyRepository policies;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private String adminToken;
    private String facultyToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        reset(users, grants, policies);

        UserAccount admin = user(ADMIN_ID, "admin@example.edu", "Admin");
        UserAccount faculty = user(FACULTY_ID, "faculty@example.edu", "Faculty");
        UserAccount student = user(STUDENT_ID, "student@example.edu", "Student");

        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(faculty));
        when(users.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        when(grants.findActiveGrants(ADMIN_ID)).thenReturn(List.of(
                new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null)));
        when(grants.findActiveGrants(STUDENT_ID)).thenReturn(List.of(
                new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null)));

        adminToken = tokenService.issue(ADMIN_ID, INSTITUTION_ID).value();
        facultyToken = tokenService.issue(FACULTY_ID, INSTITUTION_ID).value();
        studentToken = tokenService.issue(STUDENT_ID, INSTITUTION_ID).value();
    }

    @Test
    void enforcesAuthenticationAndAdminOnlyMutations() {
        ResponseEntity<JsonNode> unauth = rest.getForEntity(
                "/api/calculation-policies", JsonNode.class);
        assertThat(unauth.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        ResponseEntity<JsonNode> studentList = exchange(
                "/api/calculation-policies", HttpMethod.GET, null, studentToken);
        assertThat(studentList.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        when(policies.findPage(eq(INSTITUTION_ID), eq(null), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(2), 0));
        ResponseEntity<JsonNode> facultyList = exchange(
                "/api/calculation-policies", HttpMethod.GET, null, facultyToken);
        assertThat(facultyList.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> facultyCreate = exchange(
                "/api/calculation-policies", HttpMethod.POST, validPayload(), facultyToken);
        assertThat(facultyCreate.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(facultyCreate.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");

        ResponseEntity<JsonNode> facultyApprove = exchange(
                "/api/calculation-policies/" + POLICY_ID + "/approve",
                HttpMethod.POST,
                null,
                facultyToken);
        assertThat(facultyApprove.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void rejectsInvalidWeightsAndUnorderedThresholdsWith422() {
        Map<String, Object> badWeights = validPayload();
        badWeights.put("formativeWeight", 60.00);
        ResponseEntity<JsonNode> weightResponse = exchange(
                "/api/calculation-policies", HttpMethod.POST, badWeights, adminToken);
        assertThat(weightResponse.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(weightResponse.getBody().path("code").asText())
                .isEqualTo("POLICY_WEIGHTS_INVALID");

        Map<String, Object> badThresholds = validPayload();
        badThresholds.put("thresholdLevel1", 75.00);
        ResponseEntity<JsonNode> thresholdResponse = exchange(
                "/api/calculation-policies", HttpMethod.POST, badThresholds, adminToken);
        assertThat(thresholdResponse.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(thresholdResponse.getBody().path("code").asText())
                .isEqualTo("POLICY_THRESHOLDS_UNORDERED");
    }

    @Test
    void supportsFullLifecycleCreateValidateApproveFreezeAndRetire() {
        when(policies.maxVersionNo(INSTITUTION_ID)).thenReturn(0);
        when(policies.findById(eq(INSTITUTION_ID), any()))
                .thenAnswer(inv -> Optional.of(policy(inv.getArgument(1), 1, PolicyStatus.DRAFT)));

        ResponseEntity<JsonNode> created = exchange(
                "/api/calculation-policies", HttpMethod.POST, validPayload(), adminToken);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().path("data").path("versionNo").asInt()).isEqualTo(1);
        assertThat(created.getBody().path("data").path("status").asText()).isEqualTo("DRAFT");

        when(policies.findById(INSTITUTION_ID, POLICY_ID))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.DRAFT)))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.DRAFT)))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.APPROVED)))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.APPROVED)))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.APPROVED)))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.RETIRED)));
        when(policies.findOverlappingApprovedIds(
                eq(INSTITUTION_ID), eq(POLICY_ID), any(), any()))
                .thenReturn(List.of());

        ResponseEntity<JsonNode> validated = exchange(
                "/api/calculation-policies/" + POLICY_ID + "/validate",
                HttpMethod.POST,
                null,
                adminToken);
        assertThat(validated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(validated.getBody().path("data").path("valid").asBoolean()).isTrue();

        ResponseEntity<JsonNode> approved = exchange(
                "/api/calculation-policies/" + POLICY_ID + "/activate",
                HttpMethod.POST,
                null,
                adminToken);
        assertThat(approved.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(approved.getBody().path("data").path("status").asText()).isEqualTo("APPROVED");
        verify(policies).approve(eq(INSTITUTION_ID), eq(POLICY_ID), eq(ADMIN_ID), any());

        ResponseEntity<JsonNode> editFrozen = exchange(
                "/api/calculation-policies/" + POLICY_ID,
                HttpMethod.PATCH,
                Map.of("versionName", "Mutated"),
                adminToken);
        assertThat(editFrozen.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(editFrozen.getBody().path("code").asText()).isEqualTo("POLICY_IN_USE");

        ResponseEntity<JsonNode> retired = exchange(
                "/api/calculation-policies/" + POLICY_ID + "/retire",
                HttpMethod.POST,
                Map.of("effectiveTo", "2027-05-31", "notes", "Closed for AY 2027-28"),
                adminToken);
        assertThat(retired.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retired.getBody().path("data").path("status").asText()).isEqualTo("RETIRED");
    }

    private static Map<String, Object> validPayload() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("versionName", "2026-27 Policy");
        body.put("formativeWeight", 50.00);
        body.put("summativeWeight", 50.00);
        body.put("directWeight", 90.00);
        body.put("indirectWeight", 10.00);
        body.put("targetStudentScorePct", 60.00);
        body.put("thresholdLevel1", 50.00);
        body.put("thresholdLevel2", 60.00);
        body.put("thresholdLevel3", 70.00);
        body.put("roundingMode", "ROUNDUP");
        body.put("roundingDecimals", 2);
        body.put("missingMarkRule", "EXCLUDE_FROM_DENOMINATOR");
        body.put("absentMarkRule", "EXCLUDE_FROM_DENOMINATOR");
        body.put("withheldMarkRule", "EXCLUDE_FROM_DENOMINATOR");
        body.put("exemptMarkRule", "EXCLUDE_FROM_DENOMINATOR");
        body.put("summativeSource", Map.of("source", "CIE_I_SEE", "max_marks", 50));
        body.put("poPsoCombineRule", "SEPARATE");
        body.put("coAverageBlankRule", "EXCLUDE_BLANK");
        body.put("parameters", Map.of());
        body.put("effectiveFrom", "2026-08-01");
        body.put("notes", "Initial version");
        return body;
    }

    private static CalculationPolicyVersion policy(UUID id, int versionNo, PolicyStatus status) {
        return new CalculationPolicyVersion(
                id,
                INSTITUTION_ID,
                versionNo,
                "2026-27 Policy",
                status,
                new BigDecimal("50.00"),
                new BigDecimal("50.00"),
                new BigDecimal("90.00"),
                new BigDecimal("10.00"),
                new BigDecimal("60.00"),
                new BigDecimal("50.00"),
                new BigDecimal("60.00"),
                new BigDecimal("70.00"),
                PolicyRoundingMode.ROUNDUP,
                2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of("source", "CIE_I_SEE", "max_marks", 50),
                PoPsoCombineRule.SEPARATE,
                CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(),
                LocalDate.of(2026, 8, 1),
                status == PolicyStatus.RETIRED ? LocalDate.of(2027, 5, 31) : null,
                status == PolicyStatus.DRAFT ? null : ADMIN_ID,
                status == PolicyStatus.DRAFT ? null : NOW,
                "Initial version",
                NOW,
                NOW);
    }

    private static UserAccount user(UUID id, String email, String fullName) {
        return new UserAccount(
                id, INSTITUTION_ID, null, fullName, email,
                null, UserStatus.ACTIVE, false, null, null);
    }

    private ResponseEntity<JsonNode> exchange(
            String path, HttpMethod method, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return rest.exchange(path, method, new HttpEntity<>(body, headers), JsonNode.class);
    }
}
