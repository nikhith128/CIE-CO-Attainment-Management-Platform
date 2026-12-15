package com.cie.attainment.student.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** HTTP-level tests for student master and course roster endpoints, including IDOR scope checks. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(StudentRosterWebTest.MockedRepositories.class)
class StudentRosterWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID OTHER_COURSE_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @TestConfiguration
    static class MockedRepositories {

        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary StudentRepository studentRepository() { return mock(StudentRepository.class); }
        @Bean @Primary EnrollmentRepository enrollmentRepository() { return mock(EnrollmentRepository.class); }
        @Bean @Primary DepartmentRepository departmentRepository() { return mock(DepartmentRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary AcademicYearRepository academicYearRepository() { return mock(AcademicYearRepository.class); }
        @Bean @Primary SemesterRepository semesterRepository() { return mock(SemesterRepository.class); }
        @Bean @Primary SectionRepository sectionRepository() { return mock(SectionRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository accounts;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private RevokedTokenRepository revocations;
    @Autowired private StudentRepository students;
    @Autowired private EnrollmentRepository enrollments;
    @Autowired private DepartmentRepository departments;
    @Autowired private CourseRepository courses;
    @Autowired private AcademicYearRepository academicYears;
    @Autowired private SemesterRepository semesters;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        reset(accounts, grants, revocations, students, enrollments, departments, courses, academicYears, semesters);
        when(revocations.existsByJti(any())).thenReturn(false);

        when(accounts.findById(ADMIN_ID)).thenReturn(Optional.of(new UserAccount(
                ADMIN_ID, INST_ID, null, "Admin", "admin@example.edu", "h", UserStatus.ACTIVE, false, null, null)));
        when(accounts.findById(FACULTY_ID)).thenReturn(Optional.of(new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "faculty@example.edu", "h", UserStatus.ACTIVE, false, null, null)));

        when(grants.findActiveGrants(ADMIN_ID)).thenReturn(
                List.of(new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(
                List.of(new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));
    }

    @Test
    void facultyCannotCreateStudentMasterRecord() {
        String token = tokenService.issue(FACULTY_ID, INST_ID).value();

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/students",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "departmentId", DEPT_ID.toString(),
                        "usn", "1RV23CS001",
                        "fullName", "Asha"), bearer(token)),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminCanCreateStudentAndFacultyCanSearch() {
        String adminToken = tokenService.issue(ADMIN_ID, INST_ID).value();
        when(departments.findById(INST_ID, DEPT_ID)).thenReturn(Optional.of(
                new Department(DEPT_ID, INST_ID, "CSE", "CSE", NOW, NOW)));
        when(students.existsByUsn(INST_ID, "1RV23CS001")).thenReturn(false);
        Student student = new Student(
                UUID.randomUUID(), INST_ID, DEPT_ID, null, "1RV23CS001", "Asha",
                null, 2023, null, StudentStatus.ACTIVE, NOW, NOW);
        when(students.findById(eq(INST_ID), any())).thenReturn(Optional.of(student));

        ResponseEntity<JsonNode> created = rest.exchange(
                "/api/students",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "departmentId", DEPT_ID.toString(),
                        "usn", "1rv23cs001",
                        "fullName", "Asha",
                        "admissionYear", 2023), bearer(adminToken)),
                JsonNode.class);

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().path("data").path("usn").asText()).isEqualTo("1RV23CS001");

        String facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();
        when(students.findPage(eq(INST_ID), eq("1RV23"), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(student)));

        ResponseEntity<JsonNode> search = rest.exchange(
                "/api/students?search=1RV23",
                HttpMethod.GET,
                new HttpEntity<>(bearer(facultyToken)),
                JsonNode.class);

        assertThat(search.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(search.getBody().path("data")).hasSize(1);
    }

    @Test
    void facultyCannotAccessOtherCourseRoster() {
        String facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();
        when(courses.findById(INST_ID, OTHER_COURSE_ID)).thenReturn(Optional.of(new Course(
                OTHER_COURSE_ID, DEPT_ID, "1BCS303", "DBMS", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/courses/" + OTHER_COURSE_ID + "/students",
                HttpMethod.GET,
                new HttpEntity<>(bearer(facultyToken)),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void assignedFacultyCanEnrollStudentInOwnCourse() {
        String facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        Student student = new Student(
                UUID.randomUUID(), INST_ID, DEPT_ID, null, "1RV23CS001", "Asha",
                null, 2023, SEM_ID, StudentStatus.ACTIVE, NOW, NOW);
        when(students.findByUsn(INST_ID, "1RV23CS001")).thenReturn(Optional.of(student));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(new AcademicYear(
                YEAR_ID, INST_ID, "2025-26", LocalDate.of(2025, 8, 1), LocalDate.of(2026, 6, 1),
                AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(new Semester(
                SEM_ID, YEAR_ID, 3, null, null, NOW, NOW)));
        when(enrollments.existsEnrollment(student.id(), COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(false);
        CourseEnrollment saved = new CourseEnrollment(
                UUID.randomUUID(), student.id(), "1RV23CS001", "Asha", StudentStatus.ACTIVE,
                DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, null, null, EnrollmentStatus.ACTIVE, NOW, NOW);
        when(enrollments.findById(eq(INST_ID), eq(COURSE_ID), any())).thenReturn(Optional.of(saved));

        ResponseEntity<JsonNode> response = rest.exchange(
                "/api/courses/" + COURSE_ID + "/students",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "usn", "1rv23cs001",
                        "academicYearId", YEAR_ID.toString(),
                        "semesterId", SEM_ID.toString()), bearer(facultyToken)),
                JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().path("data").path("usn").asText()).isEqualTo("1RV23CS001");
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
