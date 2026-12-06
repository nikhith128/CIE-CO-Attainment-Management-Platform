package com.cie.attainment.course.web;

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
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseFacultyAssignment;
import com.cie.attainment.course.CourseFacultyRepository;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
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
 * End-to-end HTTP coverage for Step 7: course detail/update, course faculty assignment and
 * configurable course outcomes (including server-side course/department IDOR checks).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(CourseManagementWebTest.MockedRepositories.class)
class CourseManagementWebTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID OTHER_DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID OTHER_COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEMESTER_ID = UUID.randomUUID();
    private static final UUID SECTION_ID = UUID.randomUUID();

    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID ASSIGNED_FACULTY_ID = UUID.randomUUID();
    private static final UUID UNASSIGNED_FACULTY_ID = UUID.randomUUID();
    private static final UUID DEPT_HOD_ID = UUID.randomUUID();
    private static final UUID OTHER_HOD_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();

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
        CourseRepository courseRepository() {
            return mock(CourseRepository.class);
        }

        @Bean
        @Primary
        CourseFacultyRepository courseFacultyRepository() {
            return mock(CourseFacultyRepository.class);
        }

        @Bean
        @Primary
        CourseOutcomeRepository courseOutcomeRepository() {
            return mock(CourseOutcomeRepository.class);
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
    private CourseRepository courses;

    @Autowired
    private CourseFacultyRepository courseFaculty;

    @Autowired
    private CourseOutcomeRepository outcomes;

    @Autowired
    private AcademicYearRepository academicYears;

    @Autowired
    private SemesterRepository semesters;

    @Autowired
    private SectionRepository sections;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private String adminToken;
    private String assignedFacultyToken;
    private String unassignedFacultyToken;
    private String deptHodToken;
    private String otherHodToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        reset(users, grants, courses, courseFaculty, outcomes, academicYears, semesters, sections);

        UserAccount admin = user(ADMIN_ID, "admin@example.edu", "Admin");
        UserAccount assigned = user(ASSIGNED_FACULTY_ID, "assigned@example.edu", "Assigned Faculty");
        UserAccount unassigned = user(
                UNASSIGNED_FACULTY_ID, "other-faculty@example.edu", "Unassigned Faculty");
        UserAccount deptHod = user(DEPT_HOD_ID, "hod-cse@example.edu", "CSE HOD");
        UserAccount otherHod = user(OTHER_HOD_ID, "hod-ece@example.edu", "ECE HOD");
        UserAccount student = user(STUDENT_ID, "student@example.edu", "Student");

        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(users.findById(ASSIGNED_FACULTY_ID)).thenReturn(Optional.of(assigned));
        when(users.findById(UNASSIGNED_FACULTY_ID)).thenReturn(Optional.of(unassigned));
        when(users.findById(DEPT_HOD_ID)).thenReturn(Optional.of(deptHod));
        when(users.findById(OTHER_HOD_ID)).thenReturn(Optional.of(otherHod));
        when(users.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        when(grants.findActiveGrants(ADMIN_ID)).thenReturn(List.of(
                new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null)));
        when(grants.findActiveGrants(ASSIGNED_FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));
        when(grants.findActiveGrants(UNASSIGNED_FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant(
                        "COURSE_FACULTY", ScopeType.COURSE, null, OTHER_COURSE_ID, null)));
        when(grants.findActiveGrants(DEPT_HOD_ID)).thenReturn(List.of(
                new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPT_ID, null, null)));
        when(grants.findActiveGrants(OTHER_HOD_ID)).thenReturn(List.of(
                new UserRoleGrant(
                        "HOD_REVIEWER", ScopeType.DEPARTMENT, OTHER_DEPT_ID, null, null)));
        when(grants.findActiveGrants(STUDENT_ID)).thenReturn(List.of(
                new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null)));

        adminToken = tokenService.issue(ADMIN_ID, INSTITUTION_ID).value();
        assignedFacultyToken = tokenService.issue(ASSIGNED_FACULTY_ID, INSTITUTION_ID).value();
        unassignedFacultyToken = tokenService.issue(UNASSIGNED_FACULTY_ID, INSTITUTION_ID).value();
        deptHodToken = tokenService.issue(DEPT_HOD_ID, INSTITUTION_ID).value();
        otherHodToken = tokenService.issue(OTHER_HOD_ID, INSTITUTION_ID).value();
        studentToken = tokenService.issue(STUDENT_ID, INSTITUTION_ID).value();

        Course course = new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ",
                new BigDecimal("4.00"), "IPCC", 5, Instant.now(), Instant.now());
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course));
    }

    @Test
    void assignedFacultyAndDeptHodCanReadCourseWhileUnassignedFacultyOtherHodAndStudentAreDenied() {
        assertThat(exchange("/api/courses/" + COURSE_ID, HttpMethod.GET, null, assignedFacultyToken)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchange("/api/courses/" + COURSE_ID, HttpMethod.GET, null, deptHodToken)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> unassignedRead = exchange(
                "/api/courses/" + COURSE_ID, HttpMethod.GET, null, unassignedFacultyToken);
        assertThat(unassignedRead.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(unassignedRead.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");

        ResponseEntity<JsonNode> otherHodRead = exchange(
                "/api/courses/" + COURSE_ID, HttpMethod.GET, null, otherHodToken);
        assertThat(otherHodRead.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(otherHodRead.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");

        ResponseEntity<JsonNode> studentRead = exchange(
                "/api/courses/" + COURSE_ID, HttpMethod.GET, null, studentToken);
        assertThat(studentRead.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void hodCanReadFacultyAndOutcomesButCannotMutateCourse() {
        when(courseFaculty.findPage(eq(INSTITUTION_ID), eq(COURSE_ID), eq(null), eq(null), eq(null),
                any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(5), 0));
        when(outcomes.findPage(eq(INSTITUTION_ID), eq(COURSE_ID), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(2), 0));

        assertThat(exchange("/api/courses/" + COURSE_ID + "/faculty", HttpMethod.GET, null,
                deptHodToken).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchange("/api/courses/" + COURSE_ID + "/cos", HttpMethod.GET, null,
                deptHodToken).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> hodPatch = exchange(
                "/api/courses/" + COURSE_ID,
                HttpMethod.PATCH,
                Map.of("title", "Changed"),
                deptHodToken);
        assertThat(hodPatch.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(hodPatch.getBody().path("code").asText()).isEqualTo("AUTH_FORBIDDEN");

        ResponseEntity<JsonNode> unassignedCreateCo = exchange(
                "/api/courses/" + COURSE_ID + "/cos",
                HttpMethod.POST,
                Map.of("coCode", "CO1", "statement", "Explain OOP"),
                unassignedFacultyToken);
        assertThat(unassignedCreateCo.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void assignedFacultyCanPatchCourseAndManageConfigurableOutcomesAndReorder() {
        Course updated = new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ with Java",
                new BigDecimal("4.00"), "IPCC", 6, Instant.now(), Instant.now());
        when(courses.findById(INSTITUTION_ID, COURSE_ID))
                .thenReturn(Optional.of(new Course(
                        COURSE_ID, DEPT_ID, "1BCS302", "OOPJ",
                        new BigDecimal("4.00"), "IPCC", 5, Instant.now(), Instant.now())))
                .thenReturn(Optional.of(updated));

        ResponseEntity<JsonNode> patchResponse = exchange(
                "/api/courses/" + COURSE_ID,
                HttpMethod.PATCH,
                Map.of("title", "OOPJ with Java", "expectedCoCount", 6),
                assignedFacultyToken);
        assertThat(patchResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(patchResponse.getBody().path("data").path("expectedCoCount").asInt())
                .isEqualTo(6);

        UUID co1Id = UUID.randomUUID();
        UUID co2Id = UUID.randomUUID();
        when(outcomes.maxCoNumber(COURSE_ID)).thenReturn(0);
        when(outcomes.existsByCode(COURSE_ID, "CO1")).thenReturn(false);
        when(outcomes.existsByNumber(COURSE_ID, 1)).thenReturn(false);
        when(outcomes.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new CourseOutcome(
                        inv.getArgument(1), COURSE_ID, 1, "CO1",
                        "Explain classes and objects", new BigDecimal("60.00"),
                        Instant.now(), Instant.now())));

        ResponseEntity<JsonNode> createCo = exchange(
                "/api/courses/" + COURSE_ID + "/cos",
                HttpMethod.POST,
                Map.of("coCode", "co1",
                        "statement", "Explain classes and objects",
                        "targetValue", 60.00),
                assignedFacultyToken);
        assertThat(createCo.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createCo.getBody().path("data").path("coCode").asText()).isEqualTo("CO1");
        assertThat(createCo.getBody().path("data").path("coNumber").asInt()).isEqualTo(1);

        CourseOutcome co1 = new CourseOutcome(
                co1Id, COURSE_ID, 1, "CO1", "First", null, Instant.now(), Instant.now());
        CourseOutcome co2 = new CourseOutcome(
                co2Id, COURSE_ID, 2, "CO2", "Second", null, Instant.now(), Instant.now());
        CourseOutcome co1Moved = new CourseOutcome(
                co1Id, COURSE_ID, 2, "CO2", "First", null, Instant.now(), Instant.now());
        CourseOutcome co2Moved = new CourseOutcome(
                co2Id, COURSE_ID, 1, "CO1", "Second", null, Instant.now(), Instant.now());
        when(outcomes.findAllByCourse(INSTITUTION_ID, COURSE_ID))
                .thenReturn(List.of(co1, co2))
                .thenReturn(List.of(co2Moved, co1Moved));

        ResponseEntity<JsonNode> reorderResponse = exchange(
                "/api/courses/" + COURSE_ID + "/cos/reorder",
                HttpMethod.PUT,
                Map.of("items", List.of(
                        Map.of("id", co1Id, "coNumber", 2, "coCode", "CO2"),
                        Map.of("id", co2Id, "coNumber", 1, "coCode", "CO1"))),
                assignedFacultyToken);
        assertThat(reorderResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(reorderResponse.getBody().path("data").get(0).path("coCode").asText())
                .isEqualTo("CO1");
        assertThat(reorderResponse.getBody().path("data").get(0).path("id").asText())
                .isEqualTo(co2Id.toString());
    }

    @Test
    void adminAssignsAndRemovesCourseFacultyWithAudit() {
        when(academicYears.findById(INSTITUTION_ID, YEAR_ID)).thenReturn(Optional.of(
                new AcademicYear(YEAR_ID, INSTITUTION_ID, "2026-27",
                        LocalDate.of(2026, 8, 1), LocalDate.of(2027, 5, 31),
                        AcademicYearStatus.ACTIVE, Instant.now(), Instant.now())));
        when(semesters.findById(INSTITUTION_ID, SEMESTER_ID)).thenReturn(Optional.of(
                new Semester(SEMESTER_ID, YEAR_ID, 3, null, null, Instant.now(), Instant.now())));
        when(sections.findById(INSTITUTION_ID, SECTION_ID)).thenReturn(Optional.of(
                new Section(SECTION_ID, DEPT_ID, YEAR_ID, SEMESTER_ID, "A",
                        Instant.now(), Instant.now())));
        when(courseFaculty.existsAssignment(
                COURSE_ID, ASSIGNED_FACULTY_ID, YEAR_ID, SEMESTER_ID, SECTION_ID))
                .thenReturn(false);

        UUID assignmentId = UUID.randomUUID();
        CourseFacultyAssignment saved = new CourseFacultyAssignment(
                assignmentId, COURSE_ID, ASSIGNED_FACULTY_ID, "Assigned Faculty",
                "assigned@example.edu", YEAR_ID, SEMESTER_ID, SECTION_ID,
                Instant.now(), Instant.now());
        when(courseFaculty.findById(eq(INSTITUTION_ID), any())).thenReturn(Optional.of(saved));

        ResponseEntity<JsonNode> assignResponse = exchange(
                "/api/courses/" + COURSE_ID + "/faculty",
                HttpMethod.POST,
                Map.of("facultyUserId", ASSIGNED_FACULTY_ID,
                        "academicYearId", YEAR_ID,
                        "semesterId", SEMESTER_ID,
                        "sectionId", SECTION_ID),
                adminToken);
        assertThat(assignResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(assignResponse.getBody().path("data").path("facultyEmail").asText())
                .isEqualTo("assigned@example.edu");

        when(courseFaculty.findActiveForUser(
                INSTITUTION_ID, COURSE_ID, ASSIGNED_FACULTY_ID, null, null, null))
                .thenReturn(List.of(saved));

        ResponseEntity<Void> deleteResponse = rest.exchange(
                "/api/courses/" + COURSE_ID + "/faculty/" + ASSIGNED_FACULTY_ID + "?reason=TermEnd",
                HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(adminToken)),
                Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(courseFaculty).softDelete(assignmentId, ADMIN_ID);
    }

    private static UserAccount user(UUID id, String email, String fullName) {
        return new UserAccount(
                id, INSTITUTION_ID, DEPT_ID, fullName, email,
                null, UserStatus.ACTIVE, false, null, null);
    }

    private ResponseEntity<JsonNode> exchange(
            String path, HttpMethod method, Object body, String token) {
        HttpHeaders headers = bearerHeaders(token);
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return rest.exchange(path, method, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private static HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
