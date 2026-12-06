package com.cie.attainment.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    @Mock
    private AuditContextFactory contextFactory;

    private AuditService auditService;

    @BeforeEach
    void setUp() {
        auditService = new AuditService(
                jdbc, new ObjectMapper(), contextFactory, new AuditPayloadSanitizer());
    }

    @Test
    void writesTheAuditRowWithJsonCastsAndSanitizedPayloads() {
        UUID userId = UUID.randomUUID();
        UUID institutionId = UUID.randomUUID();
        when(contextFactory.current()).thenReturn(
                new AuditContext(institutionId, userId, "10.0.0.7", "JUnit", "corr-1"));
        UUID entityId = UUID.randomUUID();

        auditService.recordUpdate(
                "courses",
                entityId,
                Map.of("code", "CS101", "passwordHash", "secret-before"),
                Map.of("code", "CS102", "passwordHash", "secret-after"),
                "typo fix");

        ArgumentCaptor<SqlParameterSource> captor = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(contains("CAST(:beforeValues AS jsonb)"), captor.capture());
        SqlParameterSource parameters = captor.getValue();

        assertThat(parameters.getValue("institutionId")).isEqualTo(institutionId);
        assertThat(parameters.getValue("userId")).isEqualTo(userId);
        assertThat(parameters.getValue("entityName")).isEqualTo("courses");
        assertThat(parameters.getValue("entityId")).isEqualTo(entityId);
        assertThat(parameters.getValue("actionType")).isEqualTo("UPDATE");
        assertThat(parameters.getValue("reason")).isEqualTo("typo fix");
        assertThat(parameters.getValue("ipAddress")).isEqualTo("10.0.0.7");
        assertThat(parameters.getValue("userAgent")).isEqualTo("JUnit");
        assertThat(parameters.getValue("requestId")).isEqualTo("corr-1");

        String before = (String) parameters.getValue("beforeValues");
        String after = (String) parameters.getValue("afterValues");
        assertThat(before).contains("CS101").contains("[REDACTED]").doesNotContain("secret-before");
        assertThat(after).contains("CS102").contains("[REDACTED]").doesNotContain("secret-after");
    }

    @Test
    void insertsHaveNoBeforeSnapshot() {
        when(contextFactory.current()).thenReturn(
                new AuditContext(null, null, null, null, null));

        auditService.recordCreate("departments", UUID.randomUUID(), Map.of("code", "CSE"));

        ArgumentCaptor<SqlParameterSource> captor = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(any(String.class), captor.capture());

        assertThat(captor.getValue().getValue("actionType")).isEqualTo("INSERT");
        assertThat(captor.getValue().getValue("beforeValues")).isNull();
        assertThat(captor.getValue().getValue("afterValues")).isEqualTo("{\"code\":\"CSE\"}");
    }

    @Test
    void deletesHaveNoAfterSnapshot() {
        when(contextFactory.current()).thenReturn(
                new AuditContext(null, null, null, null, null));

        auditService.recordDelete("sections", UUID.randomUUID(), Map.of("code", "A"));

        ArgumentCaptor<SqlParameterSource> captor = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(any(String.class), captor.capture());

        assertThat(captor.getValue().getValue("actionType")).isEqualTo("DELETE");
        assertThat(captor.getValue().getValue("afterValues")).isNull();
    }

    @Test
    void actionsWithoutPayloadsStoreNullSnapshots() {
        when(contextFactory.current()).thenReturn(
                new AuditContext(null, null, null, null, null));

        auditService.recordAction(
                AuditAction.APPROVE, "calculation_policy_versions", UUID.randomUUID(), "approved");

        ArgumentCaptor<SqlParameterSource> captor = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(any(String.class), captor.capture());

        assertThat(captor.getValue().getValue("actionType")).isEqualTo("APPROVE");
        assertThat(captor.getValue().getValue("beforeValues")).isNull();
        assertThat(captor.getValue().getValue("afterValues")).isNull();
    }
}
