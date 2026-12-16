package com.cie.attainment.notification.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.cie.attainment.notification.Notification;
import com.cie.attainment.notification.NotificationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;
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
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(NotificationWebTest.MockedRepositories.class)
class NotificationWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID OTHER_NOTIF_ID = UUID.randomUUID();
    private static final UUID OWN_NOTIF_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T04:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary NotificationRepository notificationRepository() { return mock(NotificationRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private NotificationRepository notifications;

    @MockitoBean private NamedParameterJdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        reset(users, grants, notifications);
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INST_ID, null, "Faculty", "faculty@example.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.GLOBAL, null, null, null)));
    }

    @Test
    void unauthenticatedRequestsAreRejected() {
        ResponseEntity<JsonNode> res = rest.getForEntity("/api/notifications", JsonNode.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void listUnreadCountMarkReadAndIdorCheck() {
        Notification own = new Notification(
                OWN_NOTIF_ID, INST_ID, FACULTY_ID, "REVIEW", "Action plan approved",
                "Approved by HOD", "action_plans", UUID.randomUUID(), null, null, NOW, NOW);
        Notification ownRead = new Notification(
                OWN_NOTIF_ID, INST_ID, FACULTY_ID, "REVIEW", "Action plan approved",
                "Approved by HOD", "action_plans", own.entityId(), null, NOW, NOW, NOW);

        when(notifications.findPageByUser(eq(INST_ID), eq(FACULTY_ID), eq(false), any()))
                .thenReturn(new PageImpl<>(List.of(own)));
        when(notifications.countUnread(INST_ID, FACULTY_ID)).thenReturn(1L);
        when(notifications.findByIdForUser(INST_ID, FACULTY_ID, OWN_NOTIF_ID))
                .thenReturn(Optional.of(own))
                .thenReturn(Optional.of(ownRead));
        when(notifications.findByIdForUser(INST_ID, FACULTY_ID, OTHER_NOTIF_ID))
                .thenReturn(Optional.empty());
        when(notifications.markAllRead(eq(INST_ID), eq(FACULTY_ID), any())).thenReturn(1);

        HttpHeaders headers = authHeaders();

        ResponseEntity<JsonNode> listRes = rest.exchange(
                "/api/notifications", HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        assertThat(listRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listRes.getBody().path("data")).hasSize(1);
        assertThat(listRes.getBody().path("data").get(0).path("read").asBoolean()).isFalse();

        ResponseEntity<JsonNode> countRes = rest.exchange(
                "/api/notifications/unread-count", HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        assertThat(countRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(countRes.getBody().path("data").path("unreadCount").asLong()).isEqualTo(1L);

        ResponseEntity<JsonNode> readRes = rest.exchange(
                "/api/notifications/" + OWN_NOTIF_ID + "/read", HttpMethod.POST, new HttpEntity<>(headers), JsonNode.class);
        assertThat(readRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(readRes.getBody().path("data").path("read").asBoolean()).isTrue();

        ResponseEntity<JsonNode> idorRes = rest.exchange(
                "/api/notifications/" + OTHER_NOTIF_ID + "/read", HttpMethod.POST, new HttpEntity<>(headers), JsonNode.class);
        assertThat(idorRes.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<JsonNode> readAllRes = rest.exchange(
                "/api/notifications/read-all", HttpMethod.POST, new HttpEntity<>(headers), JsonNode.class);
        assertThat(readAllRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(readAllRes.getBody().path("data").path("markedRead").asInt()).isEqualTo(1);
    }

    private HttpHeaders authHeaders() {
        String token = tokenService.issue(FACULTY_ID, INST_ID).value();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
