package com.cie.attainment.institution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AcademicYearServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();

    @Mock
    private AcademicYearRepository academicYears;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private AcademicYearService service;

    @BeforeEach
    void setUp() {
        service = new AcademicYearService(academicYears, authorization, audit);
    }

    @Test
    void createDefaultsStatusToUpcomingAndAudits() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate end = LocalDate.of(2027, 5, 31);
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(academicYears.existsByYearName(INSTITUTION_ID, "2026-27")).thenReturn(false);

        ArgumentCaptor<AcademicYear> inserted = ArgumentCaptor.forClass(AcademicYear.class);
        when(academicYears.findById(eq(INSTITUTION_ID), any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(1);
            return Optional.of(new AcademicYear(
                    id, INSTITUTION_ID, "2026-27", start, end,
                    AcademicYearStatus.UPCOMING, Instant.now(), Instant.now()));
        });

        AcademicYear created = service.create("  2026-27 ", start, end, null);

        verify(authorization).requireInstitution(Permission.CONFIG_MANAGE);
        verify(academicYears).insert(inserted.capture(), eq(ACTOR_ID));
        assertThat(inserted.getValue().status()).isEqualTo(AcademicYearStatus.UPCOMING);
        assertThat(created.yearName()).isEqualTo("2026-27");
        verify(audit).recordCreate(eq("academic_years"), eq(created.id()), any());
    }

    @Test
    void createRejectsEndDateNotAfterStartDate() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);

        assertThatThrownBy(() -> service.create("2026-27", start, start, AcademicYearStatus.ACTIVE))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("endDate");

        verifyNoInteractions(academicYears, audit);
    }

    @Test
    void createRejectsDuplicateYearName() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate end = LocalDate.of(2027, 5, 31);
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(academicYears.existsByYearName(INSTITUTION_ID, "2026-27")).thenReturn(true);

        assertThatThrownBy(() -> service.create("2026-27", start, end, AcademicYearStatus.ACTIVE))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }
}
