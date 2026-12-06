package com.cie.attainment.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CourseFacultyServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();
    private static final UUID OTHER_DEPARTMENT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEMESTER_ID = UUID.randomUUID();
    private static final UUID SECTION_ID = UUID.randomUUID();

    @Mock
    private CourseFacultyRepository assignments;

    @Mock
    private CourseRepository courses;

    @Mock
    private UserAccountRepository users;

    @Mock
    private AcademicYearRepository academicYears;

    @Mock
    private SemesterRepository semesters;

    @Mock
    private SectionRepository sections;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private CourseFacultyService service;

    @BeforeEach
    void setUp() {
        service = new CourseFacultyService(
                assignments, courses, users, academicYears, semesters, sections,
                authorization, audit);
    }

    @Test
    void assignValidatesHierarchyInsertsAndAudits() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(activeFaculty()));
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID))
                .thenReturn(Optional.of(semester(YEAR_ID)));
        when(sections.findById(INSTITUTION_ID, SECTION_ID))
                .thenReturn(Optional.of(section(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID)));
        when(assignments.existsAssignment(
                COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, SECTION_ID))
                .thenReturn(false);
        when(assignments.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new CourseFacultyAssignment(
                        inv.getArgument(1), COURSE_ID, FACULTY_ID, "A. Faculty",
                        "faculty@example.edu", YEAR_ID, SEMESTER_ID, SECTION_ID,
                        Instant.now(), Instant.now())));

        CourseFacultyAssignment created = service.assign(
                COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, SECTION_ID);

        verify(authorization).requireCourse(Permission.COURSE_UPDATE, COURSE_ID, DEPARTMENT_ID);
        verify(assignments).insert(
                any(), eq(COURSE_ID), eq(FACULTY_ID), eq(YEAR_ID), eq(SEMESTER_ID),
                eq(SECTION_ID), eq(ACTOR_ID));
        verify(audit).recordCreate(eq("course_faculty"), eq(created.id()), any());
        assertThat(created.facultyUserId()).isEqualTo(FACULTY_ID);
    }

    @Test
    void assignRejectsSectionFromAnotherDepartment() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(activeFaculty()));
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID))
                .thenReturn(Optional.of(semester(YEAR_ID)));
        when(sections.findById(INSTITUTION_ID, SECTION_ID))
                .thenReturn(Optional.of(section(OTHER_DEPARTMENT_ID, YEAR_ID, SEMESTER_ID)));

        assertThatThrownBy(() -> service.assign(
                COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, SECTION_ID))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("department");

        verifyNoInteractions(audit);
    }

    @Test
    void assignRejectsInactiveUserAndDuplicateAssignment() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INSTITUTION_ID, DEPARTMENT_ID, "Inactive", "x@example.edu",
                null, UserStatus.INACTIVE, false, null, null)));

        assertThatThrownBy(() -> service.assign(COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("active");

        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(activeFaculty()));
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(year()));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID))
                .thenReturn(Optional.of(semester(YEAR_ID)));
        when(assignments.existsAssignment(COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, null))
                .thenReturn(true);

        assertThatThrownBy(() -> service.assign(COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void unassignSoftDeletesMatchingRowsAndAudits() {
        UUID assignmentId = UUID.randomUUID();
        CourseFacultyAssignment existing = new CourseFacultyAssignment(
                assignmentId, COURSE_ID, FACULTY_ID, "A. Faculty", "faculty@example.edu",
                YEAR_ID, SEMESTER_ID, SECTION_ID, Instant.now(), Instant.now());

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(assignments.findActiveForUser(
                INSTITUTION_ID, COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, SECTION_ID))
                .thenReturn(List.of(existing));

        service.unassign(COURSE_ID, FACULTY_ID, YEAR_ID, SEMESTER_ID, SECTION_ID, "Reassigned");

        verify(assignments).softDelete(assignmentId, ACTOR_ID);
        verify(audit).recordSoftDelete(
                eq("course_faculty"), eq(assignmentId), any(), eq("Reassigned"));
    }

    @Test
    void unassignThrowsNotFoundWhenNoActiveAssignmentMatches() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(assignments.findActiveForUser(INSTITUTION_ID, COURSE_ID, FACULTY_ID, null, null, null))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.unassign(COURSE_ID, FACULTY_ID, null, null, null, null))
                .isInstanceOf(NotFoundException.class);
    }

    private static Course course() {
        return new Course(
                COURSE_ID, DEPARTMENT_ID, "1BCS302", "OOPJ",
                new BigDecimal("4.00"), "IPCC", 6, Instant.now(), Instant.now());
    }

    private static UserAccount activeFaculty() {
        return new UserAccount(
                FACULTY_ID, INSTITUTION_ID, DEPARTMENT_ID, "A. Faculty",
                "faculty@example.edu", null, UserStatus.ACTIVE, false, null, null);
    }

    private static AcademicYear year() {
        return new AcademicYear(
                YEAR_ID, INSTITUTION_ID, "2026-27",
                LocalDate.of(2026, 8, 1), LocalDate.of(2027, 5, 31),
                AcademicYearStatus.ACTIVE, Instant.now(), Instant.now());
    }

    private static Semester semester(UUID yearId) {
        return new Semester(SEMESTER_ID, yearId, 3, null, null, Instant.now(), Instant.now());
    }

    private static Section section(UUID departmentId, UUID yearId, UUID semesterId) {
        return new Section(
                SECTION_ID, departmentId, yearId, semesterId, "A", Instant.now(), Instant.now());
    }
}
