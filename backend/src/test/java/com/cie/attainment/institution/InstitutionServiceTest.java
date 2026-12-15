package com.cie.attainment.institution;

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
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InstitutionServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Mock
    private InstitutionRepository institutions;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private InstitutionService service;

    @BeforeEach
    void setUp() {
        service = new InstitutionService(institutions, authorization, audit);
    }

    @Test
    void createNormalizesCodeSeedsDefaultsAndAudits() {
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(institutions.existsByCode("RVCE")).thenReturn(false);
        Institution stored = new Institution(
                UUID.randomUUID(), "RV College", "RVCE", "Bengaluru", NOW, NOW);
        when(institutions.findById(any())).thenReturn(Optional.of(stored));

        Institution created = service.create("  RV College ", " rvce ", " Bengaluru ");

        assertThat(created.code()).isEqualTo("RVCE");
        verify(authorization).requireInstitution(Permission.INSTITUTION_MANAGE);
        verify(institutions).insert(any(Institution.class), eq(ACTOR_ID));
        verify(institutions).seedDefaults(any(UUID.class));
        verify(audit).recordCreate(eq("institutions"), eq(stored.id()), any());
    }

    @Test
    void createRejectsDuplicateCode() {
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(institutions.existsByCode("RVCE")).thenReturn(true);

        assertThatThrownBy(() -> service.create("RV College", "rvce", null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getRejectsOtherInstitution() {
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        UUID otherId = UUID.randomUUID();

        assertThatThrownBy(() -> service.get(otherId))
                .isInstanceOf(NotFoundException.class);
    }
}
