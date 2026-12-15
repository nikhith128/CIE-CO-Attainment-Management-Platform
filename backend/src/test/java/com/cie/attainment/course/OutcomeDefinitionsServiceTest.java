package com.cie.attainment.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutcomeDefinitionsServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Mock private ProgramOutcomeRepository pos;
    @Mock private ProgramSpecificOutcomeRepository psos;
    @Mock private DepartmentRepository departments;
    @Mock private AuthorizationService authorization;
    @Mock private AuditService audit;

    private ProgramOutcomeService poService;
    private ProgramSpecificOutcomeService psoService;

    @BeforeEach
    void setUp() {
        poService = new ProgramOutcomeService(pos, authorization, audit);
        psoService = new ProgramSpecificOutcomeService(psos, departments, authorization, audit);
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
    }

    @Test
    void createPoNormalizesCodeAndAudits() {
        when(pos.existsByCode(INST_ID, "PO1")).thenReturn(false);
        ProgramOutcome stored = new ProgramOutcome(
                UUID.randomUUID(), INST_ID, "PO1", "Engineering Knowledge", null, NOW, NOW);
        when(pos.findById(eq(INST_ID), any())).thenReturn(Optional.of(stored));

        ProgramOutcome created = poService.create(" po1 ", " Engineering Knowledge ", null);

        assertThat(created.code()).isEqualTo("PO1");
        verify(authorization).requireInstitution(Permission.CONFIG_MANAGE);
        verify(pos).insert(any(ProgramOutcome.class), eq(ACTOR_ID));
        verify(audit).recordCreate(eq("program_outcomes"), eq(stored.id()), any());
    }

    @Test
    void createPoRejectsDuplicateCode() {
        when(pos.existsByCode(INST_ID, "PO1")).thenReturn(true);

        assertThatThrownBy(() -> poService.create("PO1", "Title", null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createPsoValidatesDepartmentBelongsToInstitution() {
        when(departments.findById(INST_ID, DEPT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> psoService.create(DEPT_ID, "PSO1", "Title", null))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void createPsoSucceedsWhenDepartmentExists() {
        Department dept = new Department(DEPT_ID, INST_ID, "CSE", "CSE", NOW, NOW);
        when(departments.findById(INST_ID, DEPT_ID)).thenReturn(Optional.of(dept));
        when(psos.existsByCode(DEPT_ID, "PSO1")).thenReturn(false);
        ProgramSpecificOutcome stored = new ProgramSpecificOutcome(
                UUID.randomUUID(), DEPT_ID, "PSO1", "Software", "Build systems", NOW, NOW);
        when(psos.findById(eq(INST_ID), any())).thenReturn(Optional.of(stored));

        ProgramSpecificOutcome created = psoService.create(DEPT_ID, " pso1 ", "Software", "Build systems");

        assertThat(created.code()).isEqualTo("PSO1");
        verify(audit).recordCreate(eq("program_specific_outcomes"), eq(stored.id()), any());
    }
}
