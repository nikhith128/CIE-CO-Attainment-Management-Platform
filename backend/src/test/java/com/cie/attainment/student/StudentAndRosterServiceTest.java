package com.cie.attainment.student;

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
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.institution.Section;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import java.math.BigDecimal;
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
class StudentAndRosterServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID SECTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Mock private StudentRepository students;
    @Mock private EnrollmentRepository enrollments;
    @Mock private DepartmentRepository departments;
    @Mock private CourseRepository courses;
    @Mock private AcademicYearRepository academicYears;
    @Mock private SemesterRepository semesters;
    @Mock private SectionRepository sections;
    @Mock private AuthorizationService authorization;
    @Mock private AuditService audit;

    private StudentService studentService;
    private CourseRosterService rosterService;

    @BeforeEach
    void setUp() {
        studentService = new StudentService(students, departments, semesters, authorization, audit);
        rosterService = new CourseRosterService(
                enrollments, students, courses, academicYears, semesters, sections, authorization, audit);
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
    }

    @Test
    void createNormalizesUsnAndAudits() {
        when(departments.findById(INST_ID, DEPT_ID)).thenReturn(Optional.of(
                new Department(DEPT_ID, INST_ID, "CSE", "CSE", NOW, NOW)));
        when(students.existsByUsn(INST_ID, "1RV23CS001")).thenReturn(false);
        Student stored = new Student(
                UUID.randomUUID(), INST_ID, DEPT_ID, null, "1RV23CS001", "Asha",
                "asha@example.edu", 2023, null, StudentStatus.ACTIVE, NOW, NOW);
        when(students.findById(eq(INST_ID), any())).thenReturn(Optional.of(stored));

        Student created = studentService.create(
                DEPT_ID, " 1rv23 cs001 ", " Asha ", "ASHA@EXAMPLE.EDU", 2023, null, null);

        assertThat(created.usn()).isEqualTo("1RV23CS001");
        verify(authorization).requireInstitution(Permission.STUDENT_MANAGE);
        verify(students).insert(any(Student.class), eq(ACTOR_ID));
        verify(audit).recordCreate(eq("students"), eq(stored.id()), any());
    }

    @Test
    void createRejectsDuplicateUsnWithSpecificErrorCode() {
        when(departments.findById(INST_ID, DEPT_ID)).thenReturn(Optional.of(
                new Department(DEPT_ID, INST_ID, "CSE", "CSE", NOW, NOW)));
        when(students.existsByUsn(INST_ID, "1RV23CS001")).thenReturn(true);

        assertThatThrownBy(() -> studentService.create(
                DEPT_ID, "1rv23cs001", "Asha", null, null, null, null))
                .isInstanceOf(ConflictException.class)
                .extracting(ex -> ((ConflictException) ex).errorCode())
                .isEqualTo(ErrorCode.ROSTER_DUPLICATE_USN);
    }

    @Test
    void enrollValidatesHierarchyAndEnrollsByNormalizedUsn() {
        Course course = new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW);
        Student student = new Student(
                UUID.randomUUID(), INST_ID, DEPT_ID, null, "1RV23CS001", "Asha",
                null, 2023, SEM_ID, StudentStatus.ACTIVE, NOW, NOW);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(course));
        when(students.findByUsn(INST_ID, "1RV23CS001")).thenReturn(Optional.of(student));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(
                new AcademicYear(YEAR_ID, INST_ID, "2025-26", LocalDate.of(2025, 8, 1), LocalDate.of(2026, 6, 1),
                        AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(
                new Semester(SEM_ID, YEAR_ID, 3, null, null, NOW, NOW)));
        when(sections.findById(INST_ID, SECTION_ID)).thenReturn(Optional.of(
                new Section(SECTION_ID, DEPT_ID, YEAR_ID, SEM_ID, "A", NOW, NOW)));
        when(enrollments.existsEnrollment(student.id(), COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(false);

        CourseEnrollment saved = new CourseEnrollment(
                UUID.randomUUID(), student.id(), "1RV23CS001", "Asha", StudentStatus.ACTIVE,
                DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, SECTION_ID, null, EnrollmentStatus.ACTIVE, NOW, NOW);
        when(enrollments.findById(eq(INST_ID), eq(COURSE_ID), any())).thenReturn(Optional.of(saved));

        CourseEnrollment result = rosterService.enroll(
                COURSE_ID, null, " 1rv23cs001 ", YEAR_ID, SEM_ID, SECTION_ID, null);

        assertThat(result.usn()).isEqualTo("1RV23CS001");
        verify(authorization).requireCourse(Permission.ROSTER_WRITE, COURSE_ID, DEPT_ID);
        verify(audit).recordCreate(eq("enrollments"), eq(saved.id()), any());
    }

    @Test
    void enrollRejectsInactiveStudent() {
        Course course = new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW);
        Student inactive = new Student(
                UUID.randomUUID(), INST_ID, DEPT_ID, null, "1RV23CS099", "Former",
                null, 2022, null, StudentStatus.INACTIVE, NOW, NOW);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(course));
        when(students.findById(INST_ID, inactive.id())).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> rosterService.enroll(
                COURSE_ID, inactive.id(), null, YEAR_ID, SEM_ID, null, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("ACTIVE");
    }
}
