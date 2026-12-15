package com.cie.attainment.excel.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.SectionRepository;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.marks.EntrySource;
import com.cie.attainment.marks.MarkStatus;
import com.cie.attainment.marks.StudentMark;
import com.cie.attainment.marks.StudentMarkRepository;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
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

/** HTTP integration coverage for marks Excel import preview/confirm and formula-safe export. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(MarksExcelImportExportWebTest.MockedRepositories.class)
class MarksExcelImportExportWebTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID FACULTY_ID = UUID.randomUUID();
    private static final UUID STU_1 = UUID.randomUUID();
    private static final UUID Q1 = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

    @TestConfiguration
    static class MockedRepositories {
        @Bean @Primary UserAccountRepository userAccountRepository() { return mock(UserAccountRepository.class); }
        @Bean @Primary UserRoleGrantRepository userRoleGrantRepository() { return mock(UserRoleGrantRepository.class); }
        @Bean @Primary RevokedTokenRepository revokedTokenRepository() { return mock(RevokedTokenRepository.class); }
        @Bean @Primary ImportJobRepository importJobRepository() { return mock(ImportJobRepository.class); }
        @Bean @Primary AssessmentRepository assessmentRepository() { return mock(AssessmentRepository.class); }
        @Bean @Primary AssessmentQuestionRepository assessmentQuestionRepository() { return mock(AssessmentQuestionRepository.class); }
        @Bean @Primary EnrollmentRepository enrollmentRepository() { return mock(EnrollmentRepository.class); }
        @Bean @Primary StudentMarkRepository studentMarkRepository() { return mock(StudentMarkRepository.class); }
        @Bean @Primary StudentRepository studentRepository() { return mock(StudentRepository.class); }
        @Bean @Primary CourseRepository courseRepository() { return mock(CourseRepository.class); }
        @Bean @Primary AcademicYearRepository academicYearRepository() { return mock(AcademicYearRepository.class); }
        @Bean @Primary SemesterRepository semesterRepository() { return mock(SemesterRepository.class); }
        @Bean @Primary SectionRepository sectionRepository() { return mock(SectionRepository.class); }
        @Bean @Primary CalculationStalenessRepository calculationStalenessRepository() { return mock(CalculationStalenessRepository.class); }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private TokenService tokenService;
    @Autowired private UserAccountRepository users;
    @Autowired private UserRoleGrantRepository grants;
    @Autowired private ImportJobRepository importJobs;
    @Autowired private AssessmentRepository assessments;
    @Autowired private AssessmentQuestionRepository questions;
    @Autowired private EnrollmentRepository enrollments;
    @Autowired private StudentMarkRepository studentMarks;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    private String facultyToken;

    @BeforeEach
    void setUp() {
        reset(users, grants, importJobs, assessments, questions, enrollments, studentMarks);

        UserAccount faculty = new UserAccount(
                FACULTY_ID, INST_ID, DEPT_ID, "Faculty", "fac@college.edu",
                null, UserStatus.ACTIVE, false, NOW, null);
        when(users.findById(FACULTY_ID)).thenReturn(Optional.of(faculty));
        when(grants.findActiveGrants(FACULTY_ID)).thenReturn(List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_ID, null)));
        facultyToken = tokenService.issue(FACULTY_ID, INST_ID).value();

        when(assessments.findById(INST_ID, ASSESSMENT_ID)).thenReturn(Optional.of(
                new Assessment(ASSESSMENT_ID, COURSE_ID, DEPT_ID, YEAR_ID, SEM_ID, null, null, null,
                        "CIE_I", AssessmentCategory.FORMATIVE, "CIE-I", null, null,
                        AssessmentStatus.PUBLISHED, new BigDecimal("50"), null, "{}", null, NOW, NOW, NOW)));
        when(questions.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(
                new AssessmentQuestion(Q1, ASSESSMENT_ID, null, null, 1, "1a", 1, "a", null, new BigDecimal("8.00"), NOW, NOW)));
        when(enrollments.findCourseRoster(
                eq(INST_ID), eq(COURSE_ID), eq(YEAR_ID), eq(SEM_ID), eq(null), eq(EnrollmentStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(List.of(
                        new CourseEnrollment(UUID.randomUUID(), STU_1, "1BM24CS001", "=EVIL()", StudentStatus.ACTIVE,
                                DEPT_ID, COURSE_ID, YEAR_ID, SEM_ID, null, LocalDate.of(2026, 8, 1), EnrollmentStatus.ACTIVE, NOW, NOW))));
    }

    @Test
    void previewsAndConfirmsMarksImportAndSanitizesExportWorkbook() throws IOException {
        AtomicReference<ImportJob> storedJob = new AtomicReference<>();
        Mockito.doAnswer(inv -> {
            storedJob.set(inv.getArgument(0));
            return null;
        }).when(importJobs).insert(any(ImportJob.class), eq(FACULTY_ID));

        byte[] xlsx = marksXlsx("1BM24CS001", "7.5");
        MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
        multipart.add("file", new ByteArrayResource(xlsx) {
            @Override public String getFilename() { return "marks.xlsx"; }
        });

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(facultyToken);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Idempotency-Key", UUID.randomUUID().toString());

        ResponseEntity<JsonNode> previewResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/import",
                HttpMethod.POST,
                new HttpEntity<>(multipart, headers),
                JsonNode.class);
        assertThat(previewResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(previewResp.getBody().path("data").path("readyRows").asInt()).isEqualTo(1);
        assertThat(previewResp.getBody().path("data").path("failedRows").asInt()).isZero();

        UUID jobId = UUID.fromString(previewResp.getBody().path("data").path("jobId").asText());
        when(importJobs.findById(INST_ID, jobId)).thenReturn(Optional.of(storedJob.get()));

        HttpHeaders authHeaders = new HttpHeaders();
        authHeaders.setBearerAuth(facultyToken);
        ResponseEntity<JsonNode> confirmResp = rest.exchange(
                "/api/import-jobs/" + jobId + "/confirm",
                HttpMethod.POST,
                new HttpEntity<>(authHeaders),
                JsonNode.class);
        assertThat(confirmResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(confirmResp.getBody().path("data").path("status").asText()).isEqualTo("COMPLETED");
        verify(studentMarks).upsert(any(), eq(FACULTY_ID));

        // Export verifies formula injection protection on student name "=EVIL()"
        when(studentMarks.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(
                new StudentMark(UUID.randomUUID(), STU_1, ASSESSMENT_ID, Q1,
                        new BigDecimal("7.50"), new BigDecimal("8.00"),
                        MarkStatus.ENTERED, EntrySource.IMPORT, jobId, null, NOW, NOW)));

        ResponseEntity<byte[]> exportResp = rest.exchange(
                "/api/assessments/" + ASSESSMENT_ID + "/marks/export",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders),
                byte[].class);
        assertThat(exportResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        try (XSSFWorkbook exportedWb = new XSSFWorkbook(new ByteArrayInputStream(exportResp.getBody()))) {
            Sheet sheet = exportedWb.getSheet("Marks");
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("'=EVIL()");
            assertThat(sheet.getRow(1).getCell(2).getNumericCellValue()).isEqualTo(7.5d);
        }
    }

    private static byte[] marksXlsx(String usn, String q1Mark) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("CIE-I");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("1a");
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue(usn);
            row.createCell(1).setCellValue(Double.parseDouble(q1Mark));
            wb.write(out);
            return out.toByteArray();
        }
    }
}
