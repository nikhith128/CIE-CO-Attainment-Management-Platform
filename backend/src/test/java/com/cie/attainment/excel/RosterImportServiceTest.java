package com.cie.attainment.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.PolicyException;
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
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RosterImportServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @Mock private ImportJobRepository importJobs;
    @Mock private StudentRepository students;
    @Mock private EnrollmentRepository enrollments;
    @Mock private CourseRepository courses;
    @Mock private AcademicYearRepository academicYears;
    @Mock private SemesterRepository semesters;
    @Mock private SectionRepository sections;
    @Mock private AuthorizationService authorization;
    @Mock private AuditService audit;

    private RosterImportService service;

    @BeforeEach
    void setUp() {
        service = new RosterImportService(
                new RosterExcelParser(),
                importJobs,
                students,
                enrollments,
                courses,
                academicYears,
                semesters,
                sections,
                authorization,
                audit,
                new ObjectMapper().findAndRegisterModules(),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
    }

    @Test
    void previewAndConfirmCreatesMissingStudentsEnrollsAndAudits() throws IOException {
        when(academicYears.findById(INST_ID, YEAR_ID)).thenReturn(Optional.of(new AcademicYear(
                YEAR_ID, INST_ID, "2025-26", LocalDate.of(2025, 8, 1), LocalDate.of(2026, 6, 1),
                AcademicYearStatus.ACTIVE, NOW, NOW)));
        when(semesters.findById(INST_ID, SEM_ID)).thenReturn(Optional.of(new Semester(
                SEM_ID, YEAR_ID, 3, null, null, NOW, NOW)));
        when(importJobs.findByIdempotencyKey(INST_ID, "idem-1")).thenReturn(Optional.empty());

        Student existing = new Student(
                UUID.randomUUID(), INST_ID, DEPT_ID, null, "1RV23CS001", "Asha Old",
                null, 2023, SEM_ID, StudentStatus.ACTIVE, NOW, NOW);
        when(students.findByUsns(eq(INST_ID), any())).thenReturn(List.of(existing));
        when(enrollments.findEnrolledStudentIds(COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(Set.of());

        byte[] bytes = rosterBytes(
                new String[] {"1RV23CS001", "Asha New"},
                new String[] {"1RV23CS002", "Bharath"});

        RosterImportPreview preview = service.previewImport(
                COURSE_ID, YEAR_ID, SEM_ID, null, null, "idem-1",
                "roster.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);

        assertThat(preview.status()).isEqualTo(ImportJobStatus.PREVIEW);
        assertThat(preview.totalRows()).isEqualTo(2);
        assertThat(preview.failedRows()).isZero();
        assertThat(preview.warningRows()).isEqualTo(1);
        assertThat(preview.warnings().get(0).code()).isEqualTo("ROSTER_NAME_MISMATCH");

        ArgumentCaptor<ImportJob> jobCaptor = ArgumentCaptor.forClass(ImportJob.class);
        verify(importJobs).insert(jobCaptor.capture(), eq(ACTOR_ID));
        ImportJob storedJob = jobCaptor.getValue();

        when(importJobs.findById(INST_ID, storedJob.id())).thenReturn(Optional.of(storedJob));
        RosterImportPreview confirmed = service.confirmImport(storedJob.id());

        assertThat(confirmed.status()).isEqualTo(ImportJobStatus.COMPLETED);
        assertThat(confirmed.readyRows()).isEqualTo(2);
        verify(authorization, org.mockito.Mockito.times(2))
                .requireCourse(Permission.ROSTER_WRITE, COURSE_ID, DEPT_ID);
        verify(students).insert(any(Student.class), eq(ACTOR_ID));
        verify(enrollments, org.mockito.Mockito.times(2)).insert(
                any(), any(), eq(COURSE_ID), eq(YEAR_ID), eq(SEM_ID), any(), any(), eq(EnrollmentStatus.ACTIVE), eq(ACTOR_ID));
        verify(audit, org.mockito.Mockito.times(2))
                .record(eq(AuditAction.IMPORT), eq("import_jobs"), eq(storedJob.id()), any(), any(), any());
    }

    @Test
    void previewRejectsReusedIdempotencyKeyForDifferentFile() throws IOException {
        ImportJob prior = new ImportJob(
                UUID.randomUUID(), INST_ID, COURSE_ID, null, ACTOR_ID, ImportJobType.ROSTER,
                "old.xlsx", null, 10L, "different-hash", null, "Roster", "idem-1",
                ImportJobStatus.PREVIEW, 1, 0, 0, 0, null, null, null, null, NOW, NOW);
        when(importJobs.findByIdempotencyKey(INST_ID, "idem-1")).thenReturn(Optional.of(prior));

        byte[] bytes = rosterBytes(new String[] {"1RV23CS001", "Asha"});

        assertThatThrownBy(() -> service.previewImport(
                COURSE_ID, YEAR_ID, SEM_ID, null, null, "idem-1",
                "roster.xlsx", null, bytes))
                .isInstanceOf(ConflictException.class)
                .extracting(ex -> ((ConflictException) ex).errorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
    }

    @Test
    void confirmBlocksWhenJobHasErrors() {
        UUID jobId = UUID.randomUUID();
        ImportJob errored = new ImportJob(
                jobId, INST_ID, COURSE_ID, null, ACTOR_ID, ImportJobType.ROSTER,
                "bad.xlsx", null, 10L, "hash", null, "Roster", "idem-2",
                ImportJobStatus.PREVIEW, 2, 0, 0, 1, "{}", "{}", null, null, NOW, NOW);
        when(importJobs.findById(INST_ID, jobId)).thenReturn(Optional.of(errored));

        assertThatThrownBy(() -> service.confirmImport(jobId))
                .isInstanceOf(PolicyException.class);
    }

    private static byte[] rosterBytes(String[]... rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Roster");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("Full Name");
            for (int i = 0; i < rows.length; i++) {
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(rows[i][0]);
                row.createCell(1).setCellValue(rows[i][1]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
