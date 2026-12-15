package com.cie.attainment.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserProfile;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantDetail;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.password.PasswordResetTokenRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** HTTP-level tests for {@code /api/users} and password endpoints. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(UserManagementWebTest.MockedRepositories.class)
class UserManagementWebTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @TestConfiguration
    static class MockedRepositories {

        @Bean @Primary
        UserAccountRepository userAccountRepository() {
            return mock(UserAccountRepository.class);
        }

        @Bean @Primary
        UserRoleGrantRepository userRoleGrantRepository() {
            return mock(UserRoleGrantRepository.class);
        }

        @Bean @Primary
        RevokedTokenRepository revokedTokenRepository() {
            return mock(RevokedTokenRepository.class);
        }

        @Bean @Primary
        LoginAttemptRepository loginAttemptRepository() {
            return mock(LoginAttemptRepository.class);
        }

        @Bean @Primary
        UserManagementRepository userManagementRepository() {
            return mock(UserManagementRepository.class);
        }

        @Bean @Primary
        PasswordResetTokenRepository passwordResetTokenRepository() {
            return mock(PasswordResetTokenRepository.class);
        }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository accounts;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private RevokedTokenRepository revocations;
    @Autowired private UserManagementRepository userManagement;
    @Autowired private PasswordResetTokenRepository resetTokens;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @BeforeEach
    void setUp() {
        reset(accounts, grants, revocations, userManagement, resetTokens);
        when(revocations.existsByJti(any())).thenReturn(false);

        UserAccount admin = new UserAccount(
                ADMIN_ID, INSTITUTION_ID, null, "Admin", "admin@example.edu",
                passwordEncoder.encode("correct-horse-battery"), UserStatus.ACTIVE, false, null, null);
        UserAccount faculty = new UserAccount(
                FACULTY_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                passwordEncoder.encode("correct-horse-battery"), UserStatus.ACTIVE, false, null, null);

        when(accounts.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(accounts.findById(FACULTY_ID)).thenReturn(Optional.of(faculty));
        when(grants.findActiveGrants(ADMIN_ID)).thenReturn(
                List.of(new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(
                List.of(new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null)));
    }

    @Test
    void nonAdminCannotListUsers() {
        String token = tokenService.issue(FACULTY_ID, INSTITUTION_ID).value();

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/users", HttpMethod.GET, new HttpEntity<>(bearer(token)), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");
    }

    @Test
    void adminListsUsersWithPaginationEnvelope() {
        String token = tokenService.issue(ADMIN_ID, INSTITUTION_ID).value();
        UserProfile profile = new UserProfile(
                FACULTY_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                null, UserStatus.ACTIVE, false, null, NOW, NOW);
        when(userManagement.findPage(eq(INSTITUTION_ID), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(profile)));
        when(userManagement.findActiveGrantsForUsers(List.of(FACULTY_ID)))
                .thenReturn(Map.of(FACULTY_ID, List.of(new UserRoleGrantDetail(
                        UUID.randomUUID(), FACULTY_ID, "COURSE_FACULTY",
                        ScopeType.GLOBAL, null, null, null, NOW))));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/users", HttpMethod.GET, new HttpEntity<>(bearer(token)), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("data")).hasSize(1);
        assertThat(response.getBody().path("data").get(0).path("email").asText())
                .isEqualTo("faculty@example.edu");
        assertThat(response.getBody().path("data").get(0).has("passwordHash")).isFalse();
    }

    @Test
    void adminCreatesUserAndGetsCreatedEnvelope() {
        String token = tokenService.issue(ADMIN_ID, INSTITUTION_ID).value();
        UUID roleId = UUID.randomUUID();
        when(userManagement.existsByEmail(INSTITUTION_ID, "new@example.edu")).thenReturn(false);
        when(userManagement.findRoleIdByCode(RoleCode.HOD_REVIEWER)).thenReturn(Optional.of(roleId));
        UUID deptId = UUID.randomUUID();
        when(userManagement.departmentExists(INSTITUTION_ID, deptId)).thenReturn(true);

        UserProfile created = new UserProfile(
                UUID.randomUUID(), INSTITUTION_ID, deptId, "Dr. New", "new@example.edu",
                null, UserStatus.ACTIVE, false, null, NOW, NOW);
        when(userManagement.findById(eq(INSTITUTION_ID), any())).thenReturn(Optional.of(created));
        when(userManagement.findActiveGrants(any())).thenReturn(List.of(new UserRoleGrantDetail(
                UUID.randomUUID(), created.id(), "HOD_REVIEWER",
                ScopeType.DEPARTMENT, deptId, null, null, NOW)));

        Map<String, Object> body = Map.of(
                "fullName", "Dr. New",
                "email", "New@Example.EDU",
                "departmentId", deptId.toString(),
                "roles", List.of(Map.of(
                        "role", "HOD_REVIEWER",
                        "scopeType", "DEPARTMENT",
                        "departmentId", deptId.toString())));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/users", HttpMethod.POST, new HttpEntity<>(body, bearer(token)), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().path("data").path("email").asText()).isEqualTo("new@example.edu");
    }

    @Test
    void passwordResetRequestIsPublicAndReturnsAccepted() {
        when(accounts.findByEmail("unknown@example.edu")).thenReturn(Optional.empty());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/auth/password-reset/request",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("email", "unknown@example.edu"), headers),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody().path("data").path("accepted").asBoolean()).isTrue();
    }

    @Test
    void authenticatedUserCanChangeOwnPassword() {
        String token = tokenService.issue(FACULTY_ID, INSTITUTION_ID).value();

        ResponseEntity<Void> response = rest.exchange(
                "/api/auth/change-password",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "currentPassword", "correct-horse-battery",
                        "newPassword", "brand-new-secret-123"), bearer(token)),
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void authenticatedUserCanUpdateOwnProfileViaPatchMe() {
        String token = tokenService.issue(FACULTY_ID, INSTITUTION_ID).value();
        UserProfile before = new UserProfile(
                FACULTY_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                null, UserStatus.ACTIVE, false, null, NOW, NOW);
        UserProfile after = new UserProfile(
                FACULTY_ID, INSTITUTION_ID, null, "Prof. Faculty", "faculty@example.edu",
                "9876543210", UserStatus.ACTIVE, false, null, NOW, NOW);
        when(userManagement.findById(INSTITUTION_ID, FACULTY_ID))
                .thenReturn(Optional.of(before))
                .thenReturn(Optional.of(after));
        when(userManagement.findActiveGrants(FACULTY_ID)).thenReturn(List.of());

        UserAccount refreshed = new UserAccount(
                FACULTY_ID, INSTITUTION_ID, null, "Prof. Faculty", "faculty@example.edu",
                "hash", UserStatus.ACTIVE, false, null, null);
        when(accounts.findById(FACULTY_ID))
                .thenReturn(Optional.of(refreshed));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/me",
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("fullName", "Prof. Faculty", "phone", "9876543210"), bearer(token)),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("data").path("fullName").asText()).isEqualTo("Prof. Faculty");
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
