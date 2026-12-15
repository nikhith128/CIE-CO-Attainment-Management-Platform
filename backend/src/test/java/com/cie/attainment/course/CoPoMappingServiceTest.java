package com.cie.attainment.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.RolePermissionCatalog;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.CoPoMappingService.CoPoMappingCommand;
import com.cie.attainment.course.CoPoMappingService.CoPoMatrixView;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class CoPoMappingServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @Mock private CoPoMappingRepository mappings;
    @Mock private CourseRepository courses;
    @Mock private CourseOutcomeRepository courseOutcomes;
    @Mock private ProgramOutcomeRepository programOutcomes;
    @Mock private ProgramSpecificOutcomeRepository programSpecificOutcomes;
    @Mock private CalculationStalenessRepository staleness;
    @Mock private AuditService audit;

    private CoPoMappingService service;

    @BeforeEach
    void setUp() {
        service = new CoPoMappingService(
                mappings,
                courses,
                courseOutcomes,
                programOutcomes,
                programSpecificOutcomes,
                staleness,
                new AuthorizationService(),
                audit,
                Clock.fixed(NOW, ZoneOffset.UTC));

        List<UserRoleGrant> grantList = List.of(new UserRoleGrant(
                RoleCode.COURSE_FACULTY.name(), ScopeType.COURSE, null, COURSE_ID, null));
        JwtPrincipal principal = new JwtPrincipal(
                FACULTY_ID,
                INST_ID,
                UUID.randomUUID(),
                NOW.plusSeconds(3600),
                grantList,
                RolePermissionCatalog.effectivePermissions(grantList));
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(principal, null));

        when(courses.findById(INST_ID, COURSE_ID))
                .thenReturn(Optional.of(new Course(
                        COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.0"), "THEORY", 6, NOW, NOW)));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void versionsChangesToCoPoStrengthAndFlagsCalculationStale() {
        UUID co1 = UUID.randomUUID();
        UUID po1 = UUID.randomUUID();
        UUID oldId = UUID.randomUUID();
        when(courseOutcomes.findAllByCourse(INST_ID, COURSE_ID))
                .thenReturn(List.of(new CourseOutcome(co1, COURSE_ID, 1, "CO1", "Explain", new BigDecimal("60"), NOW, NOW)));
        when(programOutcomes.findPage(eq(INST_ID), any()))
                .thenReturn(new PageImpl<>(List.of(new ProgramOutcome(po1, INST_ID, "PO1", "Knowledge", "Statement", NOW, NOW))));
        when(programSpecificOutcomes.findPage(eq(INST_ID), eq(DEPT_ID), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(mappings.findActiveByCourse(INST_ID, COURSE_ID))
                .thenReturn(List.of(new CoPoMapping(
                        oldId, co1, "CO1", po1, "PO1", null, null, 2, 1, null, NOW.minusSeconds(60), null, null, NOW, NOW)));
        when(staleness.markCourseRunsStale(COURSE_ID, FACULTY_ID)).thenReturn(1);

        CoPoMatrixView saved = service.saveMatrix(
                COURSE_ID,
                List.of(new CoPoMappingCommand(co1, po1, null, 3, "Increased alignment")));

        assertThat(saved.calculationStale()).isTrue();
        assertThat(saved.mappings()).hasSize(1);
        assertThat(saved.mappings().get(0).strength()).isEqualTo(3);
        assertThat(saved.mappings().get(0).versionNo()).isEqualTo(2);
        assertThat(saved.mappings().get(0).supersedesId()).isEqualTo(oldId);
        verify(mappings).closeMapping(oldId, NOW, FACULTY_ID);
        verify(mappings).insert(any(), eq(FACULTY_ID));
    }

    @Test
    void rejectsStrengthOutsideZeroToThreeOrBothTargetsSet() {
        UUID co1 = UUID.randomUUID();
        UUID po1 = UUID.randomUUID();
        UUID pso1 = UUID.randomUUID();

        when(courseOutcomes.findAllByCourse(INST_ID, COURSE_ID))
                .thenReturn(List.of(new CourseOutcome(co1, COURSE_ID, 1, "CO1", "Explain", new BigDecimal("60"), NOW, NOW)));
        when(programOutcomes.findPage(eq(INST_ID), any()))
                .thenReturn(new PageImpl<>(List.of(new ProgramOutcome(po1, INST_ID, "PO1", "Knowledge", "Statement", NOW, NOW))));
        when(programSpecificOutcomes.findPage(eq(INST_ID), eq(DEPT_ID), any()))
                .thenReturn(new PageImpl<>(List.of(new ProgramSpecificOutcome(pso1, DEPT_ID, "PSO1", "Title", "Stmt", NOW, NOW))));

        assertThatThrownBy(() -> service.saveMatrix(
                COURSE_ID, List.of(new CoPoMappingCommand(co1, po1, null, 4, null))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode())
                        .isEqualTo(ErrorCode.MAPPING_INVALID_STRENGTH));

        assertThatThrownBy(() -> service.saveMatrix(
                COURSE_ID, List.of(new CoPoMappingCommand(co1, po1, pso1, 2, null))))
                .isInstanceOf(ValidationException.class);
    }
}
