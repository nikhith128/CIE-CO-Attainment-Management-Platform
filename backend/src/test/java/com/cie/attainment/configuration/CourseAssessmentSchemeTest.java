package com.cie.attainment.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CourseAssessmentSchemeTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T06:00:00Z");

    private CourseAssessmentSchemeRepository repo;
    private AuthorizationService auth;
    private AuditService audit;
    private CourseAssessmentSchemeService service;

    @BeforeEach
    void setUp() {
        repo = mock(CourseAssessmentSchemeRepository.class);
        auth = mock(AuthorizationService.class);
        audit = mock(AuditService.class);
        service = new CourseAssessmentSchemeService(repo, auth, audit, Clock.fixed(NOW, ZoneOffset.UTC));
        when(auth.currentInstitutionId()).thenReturn(INST_ID);
        when(auth.currentUserId()).thenReturn(USER_ID);
    }

    @Test
    void createsCustomLabOnlySchemeAndAudits() {
        List<Map<String, Object>> components = List.of(Map.of(
                "code", "LAB_CONTINUOUS",
                "label", "Lab Evaluation",
                "kind", "SUM",
                "assessmentTypes", List.of("LAB"),
                "maxMarks", 50));

        CourseAssessmentScheme created = service.create(
                null, "lab_only", "Lab Only 50",
                new BigDecimal("50"), new BigDecimal("20"),
                components, true);

        assertThat(created.courseType()).isEqualTo("LAB_ONLY");
        assertThat(created.maxTotalMarks()).isEqualByComparingTo("50");
        verify(auth).requireInstitution(Permission.CONFIG_MANAGE);
        verify(repo).insert(created, USER_ID);
        verify(audit).record(eq(AuditAction.INSERT), eq("course_assessment_schemes"), eq(created.id()), any(), any(), any());
    }

    @Test
    void rejectsUpdatingImmutableSystemDefaultScheme() {
        UUID systemId = UUID.fromString("00000000-0000-4000-8000-000000000101");
        when(repo.findById(systemId)).thenReturn(Optional.of(new CourseAssessmentScheme(
                systemId, null, null, "THEORY", "System Theory",
                new BigDecimal("50"), null, List.of(), true, NOW, NOW)));

        assertThatThrownBy(() -> service.update(
                systemId, "THEORY", "Edited",
                new BigDecimal("50"), null,
                List.of(Map.of("code", "C1", "kind", "SUM", "assessmentType", "CIE_I")), true))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsComponentWithoutAssessmentTypes() {
        assertThatThrownBy(() -> service.create(
                null, "PROJECT", "Project",
                new BigDecimal("50"), null,
                List.of(Map.of("code", "P1", "kind", "SUM")), true))
                .isInstanceOf(ValidationException.class);
    }
}
