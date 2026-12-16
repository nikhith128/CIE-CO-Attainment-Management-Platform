package com.cie.attainment.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CalculationRun;
import com.cie.attainment.calculation.CalculationRunRepository;
import com.cie.attainment.calculation.CalculationRunStatus;
import com.cie.attainment.calculation.CalculationRunType;
import com.cie.attainment.calculation.CalculationTriggerReason;
import com.cie.attainment.calculation.CourseCoAttainmentRecord;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.storage.LocalFileObjectStorage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportingAndStorageTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID RUN_ID = UUID.randomUUID();
    private static final UUID POLICY_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T05:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void localStoragePreventsPathTraversalAndComputesSha256() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir.toString());
        assertThatThrownBy(() -> storage.store("../escape.csv", "hi".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ValidationException.class);

        var stored = storage.store("exports/test/report.csv", "a,b\n1,2\n".getBytes(StandardCharsets.UTF_8));
        assertThat(stored.sha256Hex()).matches("^[0-9a-f]{64}$");
        assertThat(storage.load("exports/test/report.csv")).asString(StandardCharsets.UTF_8).contains("a,b");
    }

    @Test
    void csvAndXlsxExportsSanitizeFormulaInjectionAndFailClosedOnBlockedReportTypes() {
        ReportSnapshotRepository snapshots = mock(ReportSnapshotRepository.class);
        CourseRepository courses = mock(CourseRepository.class);
        CalculationRunRepository runs = mock(CalculationRunRepository.class);
        CalculationResultRepository results = mock(CalculationResultRepository.class);
        CalculationPolicyRepository policies = mock(CalculationPolicyRepository.class);
        AuthorizationService auth = mock(AuthorizationService.class);
        AuditService audit = mock(AuditService.class);

        when(auth.currentInstitutionId()).thenReturn(INST_ID);
        when(auth.currentUserId()).thenReturn(USER_ID);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "=cmd|' /C calc'!A0", new BigDecimal("4"), "CORE", 5, NOW, NOW)));

        ReportSnapshotService service = new ReportSnapshotService(
                snapshots, courses, runs, results, policies, auth, audit, Clock.fixed(NOW, ZoneOffset.UTC));

        // ReportType.OTHER remains blocked; PO_PSO_ATTAINMENT is now enabled under [PROVISIONAL] rules
        assertThatThrownBy(() -> service.freezeCourseSnapshot(COURSE_ID, ReportType.OTHER, null))
                .isInstanceOf(ConflictException.class);

        // Stale or missing run fails closed
        when(runs.findCurrentSucceeded(COURSE_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.freezeCourseSnapshot(COURSE_ID, ReportType.CO_ATTAINMENT_SUMMARY, null))
                .isInstanceOf(ConflictException.class);

        CalculationRun succeeded = new CalculationRun(
                RUN_ID, COURSE_ID, POLICY_ID, CalculationRunType.FULL, CalculationRunStatus.SUCCEEDED,
                true, "a".repeat(64), null, USER_ID, CalculationTriggerReason.MANUAL,
                15, null, null, NOW, NOW, Map.of(), NOW, NOW);
        when(runs.findCurrentSucceeded(COURSE_ID)).thenReturn(Optional.of(succeeded));
        when(results.findCoAttainmentsByRun(COURSE_ID, RUN_ID)).thenReturn(List.of(
                new CourseCoAttainmentRecord(
                        UUID.randomUUID(), RUN_ID, POLICY_ID, COURSE_ID, UUID.randomUUID(),
                        YEAR_ID, SEM_ID, 1, "CO1", new BigDecimal("60.00"),
                        new BigDecimal("65.00"), new BigDecimal("2"),
                        new BigDecimal("55.00"), new BigDecimal("1"),
                        new BigDecimal("1.50"), null, null, null,
                        15, 10, BigDecimal.ZERO, Map.of(), NOW, NOW)));
        when(policies.findById(INST_ID, POLICY_ID)).thenReturn(Optional.of(new CalculationPolicyVersion(
                POLICY_ID, INST_ID, 1, "v1", PolicyStatus.APPROVED,
                new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("90"), new BigDecimal("10"),
                new BigDecimal("60"), new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                PolicyRoundingMode.ROUNDUP, 2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR, MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR, MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of(), PoPsoCombineRule.SEPARATE, CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(), LocalDate.now().minusDays(1), null, USER_ID, NOW, null, NOW, NOW)));
        when(snapshots.nextVersion(INST_ID, ReportType.CO_ATTAINMENT_SUMMARY, COURSE_ID, YEAR_ID, SEM_ID))
                .thenReturn(1);

        ReportSnapshot snap = service.freezeCourseSnapshot(COURSE_ID, ReportType.CO_ATTAINMENT_SUMMARY, null);
        verify(snapshots).insert(any(), eq(USER_ID));

        ReportExporter exporter = new ReportExporter();
        byte[] csv = exporter.render(snap, ExportFormat.CSV);
        String csvText = new String(csv, StandardCharsets.UTF_8);
        assertThat(csvText).contains("'=cmd|' /C calc'!A0");
        assertThat(csvText).contains("CO1");

        byte[] xlsx = exporter.render(snap, ExportFormat.XLSX);
        assertThat(xlsx.length).isGreaterThan(100);

        byte[] pdf = exporter.render(snap, ExportFormat.PDF);
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(500);

        ReportSnapshot poSnap = service.freezeCourseSnapshot(COURSE_ID, ReportType.PO_PSO_ATTAINMENT, null);
        assertThat(poSnap.reportType()).isEqualTo(ReportType.PO_PSO_ATTAINMENT);
    }
}
