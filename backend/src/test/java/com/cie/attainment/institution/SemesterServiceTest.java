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
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class SemesterServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();

    @Mock
    private SemesterRepository semesters;

    @Mock
    private AcademicYearRepository academicYears;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private SemesterService service;

    @BeforeEach
    void setUp() {
        service = new SemesterService(semesters, academicYears, authorization, audit);
    }

    @Test
    void listWithUnknownAcademicYearReturnsNotFound() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.list(YEAR_ID, PageRequest.of(0, 25)))
                .isInstanceOf(NotFoundException.class);

        verify(authorization).require(Permission.ACADEMIC_READ);
        verifyNoInteractions(semesters);
    }

    @Test
    void createValidatesRangePersistsAndAudits() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate end = LocalDate.of(2026, 12, 15);
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.existsByNumber(YEAR_ID, 3)).thenReturn(false);
        when(semesters.findById(eq(INSTITUTION_ID), any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(1);
            return Optional.of(new Semester(
                    id, YEAR_ID, 3, start, end, Instant.now(), Instant.now()));
        });

        Semester created = service.create(YEAR_ID, 3, start, end);

        verify(authorization).requireInstitution(Permission.CONFIG_MANAGE);
        verify(semesters).insert(any(Semester.class), eq(ACTOR_ID));
        verify(audit).recordCreate(eq("semesters"), eq(created.id()), any());
        assertThat(created.semesterNumber()).isEqualTo(3);
    }

    @Test
    void createRejectsOutOfRangeSemesterNumberAndBadDates() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);

        assertThatThrownBy(() -> service.create(YEAR_ID, 0, null, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("semesterNumber");

        LocalDate date = LocalDate.of(2026, 8, 1);
        assertThatThrownBy(() -> service.create(YEAR_ID, 3, date, date))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("endDate");
    }

    @Test
    void createRejectsDuplicateSemesterNumber() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.existsByNumber(YEAR_ID, 3)).thenReturn(true);

        assertThatThrownBy(() -> service.create(YEAR_ID, 3, null, null))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }

    private static AcademicYear year() {
        return new AcademicYear(
                YEAR_ID, INSTITUTION_ID, "2026-27",
                LocalDate.of(2026, 8, 1), LocalDate.of(2027, 5, 31),
                AcademicYearStatus.ACTIVE, Instant.now(), Instant.now());
    }
}
