package com.cie.attainment.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.jobs.ImportJobStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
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
class UserImportServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID ROLE_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @Mock private ImportJobRepository importJobs;
    @Mock private UserManagementRepository users;
    @Mock private DepartmentRepository departments;
    @Mock private AuthorizationService authorization;
    @Mock private AuditService audit;

    private UserImportService service;

    @BeforeEach
    void setUp() {
        service = new UserImportService(
                new UserExcelParser(),
                importJobs,
                users,
                departments,
                authorization,
                audit,
                new ObjectMapper().findAndRegisterModules(),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
    }

    @Test
    void previewAndConfirmCreatesUsersAndDepartmentGrants() throws IOException {
        when(importJobs.findByIdempotencyKey(INST_ID, "user-idem-1")).thenReturn(Optional.empty());
        when(departments.findAll(INST_ID)).thenReturn(
                List.of(new Department(DEPT_ID, INST_ID, "CSE", "CSE", NOW, NOW)));
        when(users.existsByEmail(INST_ID, "rao@example.edu")).thenReturn(false);
        when(users.findRoleIdByCode(RoleCode.HOD_REVIEWER)).thenReturn(Optional.of(ROLE_ID));

        byte[] bytes = userWorkbook(new String[] {"Dr. Rao", "Rao@Example.EDU", "cse", "9999999999", "HOD_REVIEWER", "DEPARTMENT"});

        RosterImportPreview preview = service.previewImport(
                null, "user-idem-1", "users.xlsx", null, bytes);

        assertThat(preview.status()).isEqualTo(ImportJobStatus.PREVIEW);
        assertThat(preview.failedRows()).isZero();
        assertThat(preview.readyRows()).isEqualTo(1);

        ArgumentCaptor<ImportJob> captor = ArgumentCaptor.forClass(ImportJob.class);
        verify(importJobs).insert(captor.capture(), eq(ACTOR_ID));
        ImportJob storedJob = captor.getValue();

        when(importJobs.findById(INST_ID, storedJob.id())).thenReturn(Optional.of(storedJob));

        RosterImportPreview confirmed = service.confirmImport(storedJob.id());

        assertThat(confirmed.status()).isEqualTo(ImportJobStatus.COMPLETED);
        verify(authorization, org.mockito.Mockito.times(2))
                .requireInstitution(Permission.USER_MANAGE);
        verify(users).insert(
                any(), eq(INST_ID), eq(DEPT_ID), eq("Dr. Rao"), eq("rao@example.edu"),
                eq(null), eq("9999999999"), eq(UserStatus.ACTIVE), eq(ACTOR_ID));
        verify(users).insertRoleGrant(
                any(), any(), eq(ROLE_ID), eq(ScopeType.DEPARTMENT), eq(DEPT_ID),
                eq(null), eq(null), eq(ACTOR_ID));
        verify(audit, org.mockito.Mockito.times(2))
                .record(eq(AuditAction.IMPORT), eq("import_jobs"), eq(storedJob.id()), any(), any(), any());
    }

    @Test
    void previewFlagsExistingEmailAndUnknownDepartmentAndBlocksConfirm() throws IOException {
        when(importJobs.findByIdempotencyKey(INST_ID, "user-idem-2")).thenReturn(Optional.empty());
        when(departments.findAll(INST_ID)).thenReturn(List.of());
        when(users.existsByEmail(INST_ID, "dup@example.edu")).thenReturn(true);

        byte[] bytes = userWorkbook(new String[] {"Dup", "dup@example.edu", "UNKNOWN", "", "", ""});

        RosterImportPreview preview = service.previewImport(
                null, "user-idem-2", "users.xlsx", null, bytes);

        assertThat(preview.failedRows()).isEqualTo(2);
        ArgumentCaptor<ImportJob> captor = ArgumentCaptor.forClass(ImportJob.class);
        verify(importJobs).insert(captor.capture(), eq(ACTOR_ID));
        when(importJobs.findById(INST_ID, captor.getValue().id())).thenReturn(Optional.of(captor.getValue()));

        assertThatThrownBy(() -> service.confirmImport(captor.getValue().id()))
                .isInstanceOf(PolicyException.class);
    }

    private static byte[] userWorkbook(String[]... rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Users");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Full Name");
            header.createCell(1).setCellValue("Email");
            header.createCell(2).setCellValue("Department Code");
            header.createCell(3).setCellValue("Phone");
            header.createCell(4).setCellValue("Role");
            header.createCell(5).setCellValue("Scope");

            for (int i = 0; i < rows.length; i++) {
                Row row = sheet.createRow(i + 1);
                for (int c = 0; c < rows[i].length; c++) {
                    if (!rows[i][c].isEmpty()) {
                        row.createCell(c).setCellValue(rows[i][c]);
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
