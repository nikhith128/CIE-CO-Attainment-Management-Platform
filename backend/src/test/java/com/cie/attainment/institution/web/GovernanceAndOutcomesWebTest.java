package com.cie.attainment.institution.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditLogEntry;
import com.cie.attainment.audit.AuditLogRepository;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.course.ProgramOutcome;
import com.cie.attainment.course.ProgramOutcomeRepository;
import com.cie.attainment.course.ProgramSpecificOutcome;
import com.cie.attainment.course.ProgramSpecificOutcomeRepository;
import com.cie.attainment.institution.Institution;
import com.cie.attainment.institution.InstitutionRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** HTTP-level tests for institutions, PO/PSO definitions and audit trail queries. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(GovernanceAndOutcomesWebTest.MockedRepositories.class)
class GovernanceAndOutcomesWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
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
        InstitutionRepository institutionRepository() {
            return mock(InstitutionRepository.class);
        }

        @Bean @Primary
        ProgramOutcomeRepository programOutcomeRepository() {
            return mock(ProgramOutcomeRepository.class);
        }

        @Bean @Primary
        ProgramSpecificOutcomeRepository programSpecificOutcomeRepository() {
            return mock(ProgramSpecificOutcomeRepository.class);
        }

        @Bean @Primary
        AuditLogRepository auditLogRepository() {
            return mock(AuditLogRepository.class);
        }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository accounts;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private RevokedTokenRepository revocations;
    @Autowired private InstitutionRepository institutions;
    @Autowired private ProgramOutcomeRepository programOutcomes;
    @Autowired private ProgramSpecificOutcomeRepository programSpecificOutcomes;
    @Autowired private AuditLogRepository auditLogs;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        reset(accounts, grants, revocations, institutions, programOutcomes, programSpecificOutcomes, auditLogs);
        when(revocations.existsByJti(any())).thenReturn(false);

        when(accounts.findById(ADMIN_ID)).thenReturn(Optional.of(new UserAccount(
                ADMIN_ID, INST_ID, null, "Admin", "admin@example.edu", "h", UserStatus.ACTIVE, false, null, null)));
        when(accounts.findById(HOD_ID)).thenReturn(Optional.of(new UserAccount(
                HOD_ID, INST_ID, DEPT_ID, "HOD", "hod@example.edu", "h", UserStatus.ACTIVE, false, null, null)));
        when(accounts.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "faculty@example.edu", "h", UserStatus.ACTIVE, false, null, null)));

        when(grants.findActiveGrants(ADMIN_ID)).thenReturn(
                List.of(new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null)));
        when(grants.findActiveGrants(HOD_ID)).thenReturn(
                List.of(new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPT_ID, null, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(
                List.of(new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null)));
    }

    @Test
    void authenticatedUserCanListOwnInstitution() {
        String token = tokenService.issue(FACULTY_ID, INST_ID).value();
        when(institutions.findPageById(eq(INST_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(
                        new Institution(INST_ID, "Demo College", "DEMO", "Bengaluru", NOW, NOW))));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/institutions", HttpMethod.GET, new HttpEntity<>(bearer(token)), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("data").get(0).path("code").asText()).isEqualTo("DEMO");
    }

    @Test
    void facultyCannotCreateProgramOutcome() {
        String token = tokenService.issue(FACULTY_ID, INST_ID).value();

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/program-outcomes",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("code", "PO1", "title", "Knowledge"), bearer(token)),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminCanListProgramSpecificOutcomes() {
        String token = tokenService.issue(ADMIN_ID, INST_ID).value();
        when(programSpecificOutcomes.findPage(eq(INST_ID), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(
                        new ProgramSpecificOutcome(
                                UUID.randomUUID(), DEPT_ID, "PSO1", "Systems", "Design", NOW, NOW))));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/program-specific-outcomes",
                HttpMethod.GET,
                new HttpEntity<>(bearer(token)),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("data").get(0).path("code").asText()).isEqualTo("PSO1");
    }

    @Test
    void hodCanQueryDepartmentScopedAuditLogsWhileFacultyIsForbidden() {
        String facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();
        ResponseEntity<JsonNode> forbidden = rest.exchange(
                "/api/audit-logs", HttpMethod.GET, new HttpEntity<>(bearer(facultyToken)), JsonNode.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        String hodToken = tokenService.issue(HOD_ID, INST_ID).value();
        when(auditLogs.findPage(eq(INST_ID), eq(List.of(DEPT_ID)), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new AuditLogEntry(
                        UUID.randomUUID(), INST_ID, FACULTY_ID, NOW, "courses", UUID.randomUUID(),
                        AuditAction.INSERT, null, "{\"code\":\"CS101\"}", null, "10.0.0.1", "JUnit", "corr-1"))));

        ResponseEntity<JsonNode> ok = rest.exchange(
                "/api/audit-logs", HttpMethod.GET, new HttpEntity<>(bearer(hodToken)), JsonNode.class);
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ok.getBody().path("data").get(0).path("afterValues").path("code").asText())
                .isEqualTo("CS101");
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
