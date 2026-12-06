package com.cie.attainment.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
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
import com.cie.attainment.common.correlation.CorrelationId;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * End-to-end HTTP coverage for sign-in, the JWT filter, {@code /api/me} and logout.
 *
 * <p>Repositories are mocks, so no database is needed; the real token service, password encoder,
 * security chain, filters and error envelope are exercised.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(AuthenticationWebTest.MockedRepositories.class)
class AuthenticationWebTest {

    private static final String EMAIL = "faculty@example.edu";
    private static final String PASSWORD = "correct-horse-battery";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();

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
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private UserRoleGrantRepository grants;

    @Autowired
    private RevokedTokenRepository revocations;

    @Autowired
    private LoginAttemptRepository loginAttempts;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UserAccount user;

    @BeforeEach
    void setUp() {
        reset(users, grants, revocations, loginAttempts);
        when(loginAttempts.failuresForUser(any(), any()))
                .thenReturn(new LoginAttemptRepository.LoginFailureWindow(0, null));
        when(loginAttempts.failuresForIp(anyString(), any())).thenReturn(0L);

        user = new UserAccount(
                USER_ID, INSTITUTION_ID, null, "A. Faculty", EMAIL,
                passwordEncoder.encode(PASSWORD), UserStatus.ACTIVE, false, null, null);
    }

    @Test
    void successfulLoginReturnsTheDocumentedEnvelope() {
        stubActiveUser();

        ResponseEntity<JsonNode> response = login(PASSWORD);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.path("data").path("token").asText()).isNotBlank();
        assertThat(body.path("data").path("user").path("email").asText()).isEqualTo(EMAIL);
        assertThat(body.path("data").path("user").path("roles").get(0).asText())
                .isEqualTo("COURSE_FACULTY");
        assertThat(body.path("data").path("expiresAt").asText()).isNotBlank();
        assertThat(body.path("meta").path("correlationId").asText())
                .isEqualTo(response.getHeaders().getFirst(CorrelationId.HEADER));
    }

    @Test
    void wrongPasswordReturnsTheStandardErrorEnvelope() {
        stubActiveUser();

        ResponseEntity<JsonNode> response = login("wrong-password");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().path("code").asText())
                .isEqualTo("AUTH_INVALID_CREDENTIALS");
        assertThat(response.getBody().path("correlationId").asText())
                .isEqualTo(response.getHeaders().getFirst(CorrelationId.HEADER));
        assertThat(response.getBody().path("path").asText()).isEqualTo("/api/auth/login");
    }

    @Test
    void issuedTokenAuthenticatesTheCurrentUserEndpoint() {
        stubActiveUser();
        String token = login(PASSWORD).getBody().path("data").path("token").asText();

        ResponseEntity<JsonNode> response = getMe(token);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("data").path("email").asText()).isEqualTo(EMAIL);
        assertThat(response.getBody().path("data").path("institutionId").asText())
                .isEqualTo(INSTITUTION_ID.toString());
        assertThat(response.getBody().path("data").path("roles").get(0).path("code").asText())
                .isEqualTo("COURSE_FACULTY");
        assertThat(response.getBody().path("data").path("permissions"))
                .extracting(JsonNode::asText)
                .contains("course:read:course", "marks:write:course")
                .doesNotContain("institution:manage");
    }

    @Test
    void logoutRevokesTheTokenSoItNoLongerAuthenticates() {
        stubActiveUser();
        String token = login(PASSWORD).getBody().path("data").path("token").asText();
        Set<String> revoked = ConcurrentHashMap.newKeySet();
        when(revocations.existsByJti(any())).thenAnswer(
                invocation -> revoked.contains(invocation.getArgument(0).toString()));
        doAnswer(invocation -> {
            revoked.add(invocation.getArgument(0).toString());
            return null;
        }).when(revocations).revoke(any(), any(), any(), any(), any());

        ResponseEntity<Void> logout = logout(token);

        assertThat(logout.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(revoked).hasSize(1);
        assertThat(getMe(token).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void meWithoutATokenIsRejectedWithTheEnvelope() {
        ResponseEntity<JsonNode> response = rest.getForEntity("/api/me", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().path("code").asText()).isEqualTo("AUTH_SESSION_EXPIRED");
        assertThat(response.getBody().path("correlationId").asText())
                .isEqualTo(response.getHeaders().getFirst(CorrelationId.HEADER));
    }

    @Test
    void aMalformedTokenIsTreatedAsAnonymous() {
        ResponseEntity<JsonNode> response = getMe("not-a-jwt");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().path("code").asText()).isEqualTo("AUTH_SESSION_EXPIRED");
    }

    @Test
    void loginValidatesTheRequestBody() {
        ResponseEntity<JsonNode> response = rest.postForEntity(
                "/api/auth/login",
                new HttpEntity<>(Map.of("username", "", "password", ""), jsonHeaders()),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().path("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.getBody().path("details").size()).isEqualTo(2);
    }

    private void stubActiveUser() {
        UserRoleGrant grant = new UserRoleGrant(
                "COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(grants.findActiveGrants(USER_ID)).thenReturn(List.of(grant));
    }

    private ResponseEntity<JsonNode> login(String password) {
        return rest.postForEntity(
                "/api/auth/login",
                new HttpEntity<>(Map.of("username", EMAIL, "password", password), jsonHeaders()),
                JsonNode.class);
    }

    private ResponseEntity<JsonNode> getMe(String token) {
        return rest.exchange(
                "/api/me", HttpMethod.GET, new HttpEntity<>(bearerHeaders(token)), JsonNode.class);
    }

    private ResponseEntity<Void> logout(String token) {
        return rest.exchange(
                "/api/auth/logout", HttpMethod.POST,
                new HttpEntity<>(bearerHeaders(token)), Void.class);
    }

    private static HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private static HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
