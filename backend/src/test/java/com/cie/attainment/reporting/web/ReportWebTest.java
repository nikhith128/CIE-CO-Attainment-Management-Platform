package com.cie.attainment.reporting.web;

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
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunRepository;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.CalculationRunType;
import com.cie.attainment.calculation.CalculationTriggerReason;
import com.cie.attainment.calculation.CourseCoAttainmentRecord;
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
import com.cie.attainment.reporting.ExportFormat;
import com.cie.attainment.reporting.ExportJob;
import com.cie.attainment.reporting.ExportJobRepository;
import com.cie.attainment.reporting.ExportJobStatus;
import com.cie.attainment.reporting.ReportSnapshot;
import com.cie.attainment.reporting.ReportSnapshotRepository;
import com.cie.attainment.reporting.ReportSnapshotStatus;
import com.cie.attainment.reporting.ReportType;
import com.cie.attainment.storage.ObjectStorage;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
@Import(ReportWebTest.MockedRepositories.class)
class ReportWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID RUN_ID = UUID.randomUUID();
    private static final UUID POLICY_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T05:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary LoginAttemptRepository loginAttemptRepository() { return mock(LoginAttemptRepository.class); }
        @Bean @Primary ReportSnapshotRepository reportSnapshotRepository() { return mock(ReportSnapshotRepository.class); }
        @Bean @Primary ExportJobRepository exportJobRepository() { return mock(ExportJobRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary CalculationRunRepository calculationRunRepository() { return mock(CalculationRunRepository.class); }
        @Bean @Primary CalculationResultRepository calculationResultRepository() { return mock(CalculationResultRepository.class); }
        @Bean @Primary CalculationPolicyRepository calculationPolicyRepository() { return mock(CalculationPolicyRepository.class); }
        @Bean @Primary ObjectStorage objectStorage() { return mock(ObjectStorage.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private ReportSnapshotRepository snapshots;
    @Autowired private ExportJobRepository exportJobs;
    @Autowired private CourseRepository courses;
    @Autowired private CalculationRunRepository runs;
    @Autowired private CalculationResultRepository results;
    @Autowired private CalculationPolicyRepository policies;
    @Autowired private ObjectStorage storage;

    @MockitoBean private NamedParameterJdbcTemplate jdbcTemplate;
    @MockitoBean private IdempotencyRepository idempotencyRepository;

    @BeforeEach
    void setUp() {
        reset(users, grants, snapshots, exportJobs, courses, runs, results, policies, storage);

        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "fac@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));

        when(users.findById(OTHER_USER_ID)).thenReturn(Optional.of(new UserAccount(
                OTHER_USER_ID, INST_ID, DEPT_ID, "Other", "other@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null)));
        when(grants.findActiveGrants(OTHER_USER_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null)));

        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        when(idempotencyRepository.tryStart(any(), any(), any())).thenReturn(true);
    }

    @Test
    void exportAndDownloadFlowEnforcesIdempotencyAndScope() {
        when(runs.findCurrentSucceeded(COURSE_ID)).thenReturn(Optional.of(new CalculationRun(
                RUN_ID, COURSE_ID, POLICY_ID, CalculationRunType.FULL, CalculationRunStatus.SUCCEEDED,
                true, "a".repeat(64), null, FACULTY_ID, CalculationTriggerReason.MANUAL,
                10, null, null, NOW, NOW, Map.of(), NOW, NOW)));
        when(results.findCoAttainmentsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of(
                new CourseCoAttainmentRecord(
                        UUID.randomUUID(), RUN_ID, POLICY_ID, COURSE_ID, UUID.randomUUID(),
                        YEAR_ID, SEM_ID, 1, "CO1", new BigDecimal("60.00"),
                        new BigDecimal("70.00"), new BigDecimal("3"),
                        new BigDecimal("60.00"), new BigDecimal("2"),
                        new BigDecimal("2.50"), null, null, null,
                        10, 7, BigDecimal.ZERO, Map.of(), NOW, NOW)));
        when(policies.findById(INST_ID, POLICY_ID)).thenReturn(Optional.of(new CalculationPolicyVersion(
                POLICY_ID, INST_ID, 1, "2026-v1", PolicyStatus.APPROVED,
                new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("90"), new BigDecimal("10"),
                new BigDecimal("60"), new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                PolicyRoundingMode.ROUNDUP, 2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR, MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR, MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of(), PoPsoCombineRule.SEPARATE, CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(), LocalDate.now().minusDays(1), null, FACULTY_ID, NOW, null, NOW, NOW)));
        when(snapshots.nextVersion(any(), any(), any(), any(), any())).thenReturn(1);
        when(storage.store(any(), any())).thenReturn(
                new ObjectStorage.StoredObject("exports/key.pdf", "c".repeat(64), 42L));

        HttpHeaders facHeaders = new HttpHeaders();
        facHeaders.setBearerAuth(tokenService.issue(FACULTY_ID, INST_ID).value());
        facHeaders.setContentType(MediaType.APPLICATION_JSON);
        facHeaders.set("Idempotency-Key", UUID.randomUUID().toString());

        // [PROVISIONAL OQ-14] Export without an APPROVED snapshot fails with 409 CONFLICT
        ResponseEntity<JsonNode> unapproved = rest.exchange(
                "/api/reports/export",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "courseId", COURSE_ID,
                        "reportType", "CO_ATTAINMENT_SUMMARY",
                        "format", "PDF"), facHeaders),
                JsonNode.class);
        assertThat(unapproved.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        UUID draftSnapId = UUID.randomUUID();
        when(snapshots.findById(INST_ID, draftSnapId)).thenReturn(Optional.of(new ReportSnapshot(
                draftSnapId, INST_ID, DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, POLICY_ID, RUN_ID,
                ReportType.CO_ATTAINMENT_SUMMARY, 1, ReportSnapshotStatus.GENERATED,
                Map.of("courseCode", "1BCS302", "courseTitle", "OOPJ", "coAttainments", List.of()),
                Map.of(), Map.of("versionName", "2026-v1"), null, null, null, FACULTY_ID, NOW, null, NOW, NOW)));
        facHeaders.set("Idempotency-Key", UUID.randomUUID().toString());
        ResponseEntity<JsonNode> draftDenied = rest.exchange(
                "/api/reports/export",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "courseId", COURSE_ID,
                        "reportSnapshotId", draftSnapId,
                        "reportType", "CO_ATTAINMENT_SUMMARY",
                        "format", "PDF"), facHeaders),
                JsonNode.class);
        assertThat(draftDenied.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        UUID snapId = UUID.randomUUID();
        when(snapshots.findById(INST_ID, snapId)).thenReturn(Optional.of(new ReportSnapshot(
                snapId, INST_ID, DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, POLICY_ID, RUN_ID,
                ReportType.CO_ATTAINMENT_SUMMARY, 1, ReportSnapshotStatus.APPROVED,
                Map.of("courseCode", "1BCS302", "courseTitle", "OOPJ", "coAttainments", List.of()),
                Map.of(), Map.of("versionName", "2026-v1"), null, null, null, FACULTY_ID, NOW, null, NOW, NOW)));

        String idemKey = UUID.randomUUID().toString();
        facHeaders.set("Idempotency-Key", idemKey);

        ResponseEntity<JsonNode> started = rest.exchange(
                "/api/reports/export",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "courseId", COURSE_ID,
                        "reportSnapshotId", snapId,
                        "reportType", "CO_ATTAINMENT_SUMMARY",
                        "format", "PDF"), facHeaders),
                JsonNode.class);
        assertThat(started.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(started.getBody().path("data").path("status").asText()).isEqualTo("SUCCEEDED");
        UUID jobId = UUID.fromString(started.getBody().path("data").path("jobId").asText());

        ExportJob completedJob = new ExportJob(
                jobId, INST_ID, COURSE_ID, snapId, FACULTY_ID,
                ReportType.CO_ATTAINMENT_SUMMARY, "COURSE", ExportFormat.PDF, ExportJobStatus.SUCCEEDED,
                100, idemKey, "1BCS302-co_attainment_summary-v1.pdf", "exports/key.pdf",
                "c".repeat(64), Instant.now().plusSeconds(3600), null, null, NOW, NOW, NOW, NOW);
        when(exportJobs.findById(INST_ID, jobId)).thenReturn(Optional.of(completedJob));
        when(storage.load("exports/key.pdf")).thenReturn("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));

        ResponseEntity<byte[]> downloaded = rest.exchange(
                "/api/report-jobs/" + jobId + "/download",
                HttpMethod.GET,
                new HttpEntity<>(facHeaders),
                byte[].class);
        assertThat(downloaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(new String(downloaded.getBody(), StandardCharsets.US_ASCII)).startsWith("%PDF-");

        // Another faculty without course scope cannot download the job
        HttpHeaders otherHeaders = new HttpHeaders();
        otherHeaders.setBearerAuth(tokenService.issue(OTHER_USER_ID, INST_ID).value());
        ResponseEntity<JsonNode> forbidden = rest.exchange(
                "/api/report-jobs/" + jobId + "/download",
                HttpMethod.GET,
                new HttpEntity<>(otherHeaders),
                JsonNode.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // [PROVISIONAL OQ-11] Student self-report is built cleanly and switched OFF by default (403)
        ResponseEntity<JsonNode> selfReport = rest.exchange(
                "/api/students/" + UUID.randomUUID() + "/courses/" + COURSE_ID + "/report",
                HttpMethod.GET,
                new HttpEntity<>(facHeaders),
                JsonNode.class);
        assertThat(selfReport.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
