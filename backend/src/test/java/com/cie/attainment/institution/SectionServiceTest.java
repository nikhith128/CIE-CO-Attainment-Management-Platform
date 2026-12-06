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

@ExtendWith(MockitoExtension.class)
class SectionServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID OTHER_YEAR_ID = UUID.randomUUID();
    private static final UUID SEMESTER_ID = UUID.randomUUID();

    @Mock
    private SectionRepository sections;

    @Mock
    private DepartmentRepository departments;

    @Mock
    private AcademicYearRepository academicYears;

    @Mock
    private SemesterRepository semesters;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private SectionService service;

    @BeforeEach
    void setUp() {
        service = new SectionService(
                sections, departments, academicYears, semesters, authorization, audit);
    }

    @Test
    void createValidatesHierarchyPersistsAndAudits() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID))
                .thenReturn(Optional.of(semester(YEAR_ID)));
        when(sections.exists(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A")).thenReturn(false);
        when(sections.findById(eq(INSTITUTION_ID), any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(1);
            return Optional.of(new Section(
                    id, DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A", Instant.now(), Instant.now()));
        });

        Section created = service.create(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, " A ");

        verify(authorization).requireInstitution(Permission.CONFIG_MANAGE);
        verify(sections).insert(any(Section.class), eq(ACTOR_ID));
        verify(audit).recordCreate(eq("sections"), eq(created.id()), any());
        assertThat(created.name()).isEqualTo("A");
    }

    @Test
    void createRejectsSemesterFromDifferentAcademicYear() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID))
                .thenReturn(Optional.of(semester(OTHER_YEAR_ID)));

        assertThatThrownBy(() -> service.create(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("academicYearId");

        verifyNoInteractions(sections, audit);
    }

    @Test
    void createRejectsCrossInstitutionDepartmentAsNotFound() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A"))
                .isInstanceOf(NotFoundException.class);

        verifyNoInteractions(sections, audit);
    }

    @Test
    void createRejectsDuplicateSectionName() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID))
                .thenReturn(Optional.of(semester(YEAR_ID)));
        when(sections.exists(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A")).thenReturn(true);

        assertThatThrownBy(() -> service.create(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A"))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }

    private static Department department() {
        return new Department(
                DEPARTMENT_ID, INSTITUTION_ID, "Computer Science", "CSE",
                Instant.now(), Instant.now());
    }

    private static AcademicYear year() {
        return new AcademicYear(
                YEAR_ID, INSTITUTION_ID, "2026-27",
                LocalDate.of(2026, 8, 1), LocalDate.of(2027, 5, 31),
                AcademicYearStatus.ACTIVE, Instant.now(), Instant.now());
    }

    private static Semester semester(UUID yearId) {
        return new Semester(
                SEMESTER_ID, yearId, 3, null, null, Instant.now(), Instant.now());
    }
}
