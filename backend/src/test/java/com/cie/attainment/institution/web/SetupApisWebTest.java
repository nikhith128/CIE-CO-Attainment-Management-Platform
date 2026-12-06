package com.cie.attainment.institution.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.common.correlation.CorrelationId;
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

/**
 * End-to-end HTTP coverage for Step 6 setup endpoints: departments, academic years, semesters,
 * sections and the course catalogue.
 *
 * <p>Exercises the real Spring Security chain, method security ({@code @PreAuthorize}),
 * {@code AuthorizationService}, {@code GlobalExceptionHandler}, {@code PageRequestFactory},
 * {@code AuditService} and DTO validation without a database.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(SetupApisWebTest.MockedRepositories.class)
class SetupApisWebTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID HOD_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEMESTER_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();

    @TestConfiguration
    static class MockedRepositories {

        @Bean
        @Primary
        UserAccountRepository userAccountRepository() {
            return mock(UserAccountRepository.class);
        }

        @Bean
        @Primary
        UserRoleGrantRepository userRoleGrantRepository() {
            return mock(UserRoleGrantRepository.class);
        }

        @Bean
        @Primary
        RevokedTokenRepository revokedTokenRepository() {
            return mock(RevokedTokenRepository.class);
        }

        @Bean
        @Primary
        LoginAttemptRepository loginAttemptRepository() {
            return mock(LoginAttemptRepository.class);
        }

        @Bean
        @Primary
        DepartmentRepository departmentRepository() {
            return mock(DepartmentRepository.class);
        }

        @Bean
        @Primary
        AcademicYearRepository academicYearRepository() {
            return mock(AcademicYearRepository.class);
        }

        @Bean
        @Primary
        SemesterRepository semesterRepository() {
            return mock(SemesterRepository.class);
        }

        @Bean
        @Primary
        SectionRepository sectionRepository() {
            return mock(SectionRepository.class);
        }

        @Bean
        @Primary
        CourseRepository courseRepository() {
            return mock(CourseRepository.class);
        }
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private UserRoleGrantRepository grants;

    @Autowired
    private DepartmentRepository departments;

    @Autowired
    private AcademicYearRepository academicYears;

    @Autowired
    private SemesterRepository semesters;

    @Autowired
    private SectionRepository sections;

    @Autowired
    private CourseRepository courses;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private String adminToken;
    private String facultyToken;
    private String hodToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        reset(users, grants, departments, academicYears, semesters, sections, courses);

        UserAccount admin = activeUser(ADMIN_ID, "admin@example.edu", "System Admin");
        UserAccount faculty = activeUser(FACULTY_ID, "faculty@example.edu", "A. Faculty");
        UserAccount hod = activeUser(HOD_ID, "hod@example.edu", "HOD Reviewer");
        UserAccount student = activeUser(STUDENT_ID, "student@example.edu", "Student User");

        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(faculty));
        when(users.findById(HOD_ID)).thenReturn(Optional.of(hod));
        when(users.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        when(grants.findActiveGrants(ADMIN_ID)).thenReturn(List.of(
                new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null)));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));
        when(grants.findActiveGrants(HOD_ID)).thenReturn(List.of(
                new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPARTMENT_ID, null, null)));
        when(grants.findActiveGrants(STUDENT_ID)).thenReturn(List.of(
                new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null)));

        adminToken = tokenService.issue(ADMIN_ID, INSTITUTION_ID).value();
        facultyToken = tokenService.issue(FACULTY_ID, INSTITUTION_ID).value();
        hodToken = tokenService.issue(HOD_ID, INSTITUTION_ID).value();
        studentToken = tokenService.issue(STUDENT_ID, INSTITUTION_ID).value();
    }

    @Test
    void unauthenticatedGetDepartmentsReturns401Envelope() {
        ResponseEntity<JsonNode> response = rest.getForEntity("/api/departments", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().path("code").asText()).isEqualTo("AUTH_SESSION_EXPIRED");
    }

    @Test
    void studentCannotReadSetupEndpoints() {
        ResponseEntity<JsonNode> response = get("/api/departments", studentToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");
        assertThat(response.getBody().path("correlationId").asText())
                .isEqualTo(response.getHeaders().getFirst(CorrelationId.HEADER));
    }

    @Test
    void facultyCanListSetupResourcesButCannotCreateThem() {
        Department department = new Department(
                DEPARTMENT_ID, INSTITUTION_ID, "Computer Science", "CSE",
                Instant.now(), Instant.now());
        when(departments.findPage(eq(INSTITUTION_ID), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(department), inv.getArgument(1), 1));
        when(semesters.findPage(eq(INSTITUTION_ID), eq(null), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(2), 0));

        ResponseEntity<JsonNode> listResponse = get("/api/departments", facultyToken);
        assertThat(listResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listResponse.getBody().path("data").get(0).path("code").asText())
                .isEqualTo("CSE");
        assertThat(listResponse.getBody().path("page").path("totalElements").asLong()).isEqualTo(1L);

        ResponseEntity<JsonNode> semestersResponse = get("/api/semesters", facultyToken);
        assertThat(semestersResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> createDept = post(
                "/api/departments",
                Map.of("name", "Electronics", "code", "ECE"),
                facultyToken);
        assertThat(createDept.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(createDept.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");

        ResponseEntity<JsonNode> createCourse = post(
                "/api/courses",
                Map.of("departmentId", DEPARTMENT_ID, "code", "CS101",
                        "title", "Intro", "credits", 3.00),
                hodToken);
        assertThat(createCourse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(createCourse.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");
    }

    @Test
    void adminCreatesDepartmentAcademicYearSemesterSectionAndCourse() {
        when(departments.existsByCode(INSTITUTION_ID, "CSE")).thenReturn(false);
        when(departments.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new Department(inv.getArgument(1), INSTITUTION_ID, "Computer Science", "CSE",
                        Instant.now(), Instant.now())));

        ResponseEntity<JsonNode> deptResponse = post(
                "/api/departments",
                Map.of("name", "Computer Science", "code", "cse"),
                adminToken);
        assertThat(deptResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(deptResponse.getBody().path("data").path("code").asText()).isEqualTo("CSE");

        LocalDate yearStart = LocalDate.of(2026, 8, 1);
        LocalDate yearEnd = LocalDate.of(2027, 5, 31);
        when(academicYears.existsByYearName(INSTITUTION_ID, "2026-27")).thenReturn(false);
        when(academicYears.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new AcademicYear(inv.getArgument(1), INSTITUTION_ID, "2026-27",
                        yearStart, yearEnd, AcademicYearStatus.UPCOMING,
                        Instant.now(), Instant.now())));

        ResponseEntity<JsonNode> yearResponse = post(
                "/api/academic-years",
                Map.of("yearName", "2026-27", "startDate", "2026-08-01", "endDate", "2027-05-31"),
                adminToken);
        assertThat(yearResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(yearResponse.getBody().path("data").path("status").asText())
                .isEqualTo("UPCOMING");

        when(semesters.existsByNumber(YEAR_ID, 3)).thenReturn(false);
        when(semesters.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new Semester(inv.getArgument(1), YEAR_ID, 3, null, null,
                        Instant.now(), Instant.now())));

        ResponseEntity<JsonNode> semResponse = post(
                "/api/semesters",
                Map.of("academicYearId", YEAR_ID, "semesterNumber", 3),
                adminToken);
        assertThat(semResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(semResponse.getBody().path("data").path("semesterNumber").asInt()).isEqualTo(3);

        when(sections.exists(DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A")).thenReturn(false);
        when(sections.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new Section(inv.getArgument(1), DEPARTMENT_ID, YEAR_ID, SEMESTER_ID, "A",
                        Instant.now(), Instant.now())));

        ResponseEntity<JsonNode> secResponse = post(
                "/api/sections",
                Map.of("departmentId", DEPARTMENT_ID,
                        "academicYearId", YEAR_ID,
                        "semesterId", SEMESTER_ID,
                        "sectionName", "A"),
                adminToken);
        assertThat(secResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(secResponse.getBody().path("data").path("sectionName").asText()).isEqualTo("A");

        when(courses.existsByCode(DEPARTMENT_ID, "1BCS302")).thenReturn(false);
        when(courses.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new Course(inv.getArgument(1), DEPARTMENT_ID, "1BCS302", "OOPJ",
                        new BigDecimal("4.00"), "IPCC", 5, Instant.now(), Instant.now())));

        ResponseEntity<JsonNode> courseResponse = post(
                "/api/courses",
                Map.of("departmentId", DEPARTMENT_ID,
                        "code", "1bcs302",
                        "title", "OOPJ",
                        "credits", 4.00,
                        "courseType", "IPCC",
                        "expectedCoCount", 5),
                adminToken);
        assertThat(courseResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(courseResponse.getBody().path("data").path("code").asText())
                .isEqualTo("1BCS302");
        assertThat(courseResponse.getBody().path("data").path("expectedCoCount").asInt())
                .isEqualTo(5);

        verify(departments).insert(any(), eq(ADMIN_ID));
        verify(academicYears).insert(any(), eq(ADMIN_ID));
        verify(semesters).insert(any(), eq(ADMIN_ID));
        verify(sections).insert(any(), eq(ADMIN_ID));
        verify(courses).insert(any(), eq(ADMIN_ID));
    }

    @Test
    void invalidPaginationSortAndUnknownJsonFieldsAreRejectedWith400() {
        ResponseEntity<JsonNode> badSize = get("/api/courses?size=200", facultyToken);
        assertThat(badSize.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badSize.getBody().path("code").asText()).isEqualTo("VALIDATION_FAILED");

        ResponseEntity<JsonNode> badSort = get("/api/courses?sort=bogus,asc", facultyToken);
        assertThat(badSort.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badSort.getBody().path("code").asText()).isEqualTo("VALIDATION_FAILED");

        ResponseEntity<JsonNode> unknownProperty = post(
                "/api/courses",
                Map.of("departmentId", DEPARTMENT_ID,
                        "code", "CS101",
                        "title", "Intro",
                        "credits", 3.00,
                        "academicYearId", YEAR_ID),
                adminToken);
        assertThat(unknownProperty.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unknownProperty.getBody().path("code").asText()).isEqualTo("UNKNOWN_PROPERTY");
    }

    private static UserAccount activeUser(UUID id, String email, String name) {
        return new UserAccount(
                id, INSTITUTION_ID, DEPARTMENT_ID, name, email,
                null, UserStatus.ACTIVE, false, null, null);
    }

    private ResponseEntity<JsonNode> get(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> post(String path, Map<String, Object> body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return rest.postForEntity(path, new HttpEntity<>(body, headers), JsonNode.class);
    }
}
