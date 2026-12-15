package com.cie.attainment.excel.web;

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
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.jobs.ImportJobStatus;
import com.cie.attainment.jobs.ImportJobType;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.StudentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** HTTP-level tests for Excel roster import and job status/cancel endpoints. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(JobsAndRosterImportWebTest.MockedRepositories.class)
class JobsAndRosterImportWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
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
        @Bean @Primary ImportJobRepository importJobRepository() { return mock(ImportJobRepository.class); }
        @Bean @Primary StudentRepository studentRepository() { return mock(StudentRepository.class); }
        @Bean @Primary EnrollmentRepository enrollmentRepository() { return mock(EnrollmentRepository.class); }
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
    @Autowired private ImportJobRepository importJobs;
    @Autowired private StudentRepository students;
    @Autowired private EnrollmentRepository enrollments;
    @Autowired private CourseRepository courses;
    @Autowired private AcademicYearRepository academicYears;
    @Autowired private SemesterRepository semesters;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        reset(accounts, grants, revocations, importJobs, students, enrollments, courses, academicYears, semesters);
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
    void facultyUploadsRosterWorkbookAndReceivesPreview() throws IOException {
        String token = tokenService.issue(FACULTY_ID, INST_ID).value();
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(new AcademicYear(
                YEAR_ID, INST_ID, "2025-26", LocalDate.of(2025, 8, 1), LocalDate.of(2026, 6, 1),
                AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(new Semester(
                SEM_ID, YEAR_ID, 3, null, null, NOW, NOW)));
        String idempotencyKey = UUID.randomUUID().toString();
        when(importJobs.findByIdempotencyKey(INST_ID, idempotencyKey)).thenReturn(Optional.empty());
        when(students.findByUsns(eq(INST_ID), any())).thenReturn(List.of());
        when(enrollments.findEnrolledStudentIds(COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(Set.of());

        byte[] xlsx = rosterXlsx();
        MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
        multipart.add("file", new ByteArrayResource(xlsx) {
            @Override
            public String getFilename() {
                return "roster.xlsx";
            }
        });

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Idempotency-Key", idempotencyKey);

        String url = "/api/courses/" + COURSE_ID + "/students/import?academicYearId=" + YEAR_ID
                + "&semesterId=" + SEM_ID;
        ResponseEntity<JsonNode> response = rest.exchange(
                url, HttpMethod.POST, new HttpEntity<>(multipart, headers), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("data").path("status").asText()).isEqualTo("PREVIEW");
        assertThat(response.getBody().path("data").path("totalRows").asInt()).isEqualTo(1);
    }

    @Test
    void jobOwnerCanViewAndCancelPreviewJobWhileAdminListsAllJobs() {
        UUID jobId = UUID.randomUUID();
        ImportJob previewJob = new ImportJob(
                jobId, INST_ID, COURSE_ID, null, FACULTY_ID, ImportJobType.ROSTER,
                "roster.xlsx", null, 100L, "hash", null, "Roster", "key-1",
                ImportJobStatus.PREVIEW, 10, 0, 0, 0, null, null, null, null, NOW, NOW);
        ImportJob cancelledJob = new ImportJob(
                jobId, INST_ID, COURSE_ID, null, FACULTY_ID, ImportJobType.ROSTER,
                "roster.xlsx", null, 100L, "hash", null, "Roster", "key-1",
                ImportJobStatus.CANCELLED, 10, 0, 0, 0, null, null, NOW, NOW, NOW, NOW);

        when(importJobs.findById(INST_ID, jobId))
                .thenReturn(Optional.of(previewJob))
                .thenReturn(Optional.of(cancelledJob));

        String facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();
        HttpHeaders facultyHeaders = new HttpHeaders();
        facultyHeaders.setBearerAuth(facultyToken);

        ResponseEntity<JsonNode> cancelled = rest.exchange(
                "/api/jobs/" + jobId + "/cancel",
                HttpMethod.POST,
                new HttpEntity<>(facultyHeaders),
                JsonNode.class);
        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cancelled.getBody().path("data").path("status").asText()).isEqualTo("CANCELLED");

        String adminToken = tokenService.issue(ADMIN_ID, INST_ID).value();
        HttpHeaders adminHeaders = new HttpHeaders();
        adminHeaders.setBearerAuth(adminToken);
        when(importJobs.findPage(eq(INST_ID), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(cancelledJob)));

        ResponseEntity<JsonNode> list = rest.exchange(
                "/api/jobs", HttpMethod.GET, new HttpEntity<>(adminHeaders), JsonNode.class);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(list.getBody().path("data")).hasSize(1);
    }

    private static byte[] rosterXlsx() throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Roster");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("Full Name");
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("1RV23CS001");
            row.createCell(1).setCellValue("Asha");
            wb.write(out);
            return out.toByteArray();
        }
    }
}
