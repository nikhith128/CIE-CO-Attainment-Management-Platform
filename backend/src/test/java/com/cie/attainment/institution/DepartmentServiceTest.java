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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();

    @Mock
    private DepartmentRepository departments;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private DepartmentService service;

    @BeforeEach
    void setUp() {
        service = new DepartmentService(departments, authorization, audit);
    }

    @Test
    void listRequiresDepartmentReadAndScopesToInstitution() {
        PageRequest pageable = PageRequest.of(0, 25);
        Department row = new Department(
                UUID.randomUUID(), INSTITUTION_ID, "Computer Science", "CSE",
                Instant.now(), Instant.now());
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(departments.findPage(INSTITUTION_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(row), pageable, 1));

        Page<Department> result = service.list(pageable);

        verify(authorization).require(Permission.DEPARTMENT_READ);
        assertThat(result.getContent()).containsExactly(row);
    }

    @Test
    void createNormalizesFieldsPersistsAndAudits() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.existsByCode(INSTITUTION_ID, "CSE")).thenReturn(false);

        ArgumentCaptor<Department> inserted = ArgumentCaptor.forClass(Department.class);
        when(departments.findById(eq(INSTITUTION_ID), any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(1);
            return Optional.of(new Department(
                    id, INSTITUTION_ID, "Computer Science", "CSE",
                    Instant.now(), Instant.now()));
        });

        Department created = service.create("  Computer Science ", " cse ");

        verify(authorization).requireInstitution(Permission.DEPARTMENT_MANAGE);
        verify(departments).insert(inserted.capture(), eq(ACTOR_ID));
        assertThat(inserted.getValue().code()).isEqualTo("CSE");
        assertThat(inserted.getValue().name()).isEqualTo("Computer Science");
        assertThat(created.code()).isEqualTo("CSE");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> snapshot = ArgumentCaptor.forClass(Map.class);
        verify(audit).recordCreate(eq("departments"), eq(created.id()), snapshot.capture());
        assertThat(snapshot.getValue())
                .containsEntry("code", "CSE")
                .containsEntry("institutionId", INSTITUTION_ID);
    }

    @Test
    void createRejectsDuplicateCode() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.existsByCode(INSTITUTION_ID, "CSE")).thenReturn(true);

        assertThatThrownBy(() -> service.create("Computer Science", "cse"))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }

    @Test
    void createTranslatesDatabaseUniqueViolationToConflict() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.existsByCode(INSTITUTION_ID, "CSE")).thenReturn(false);
        org.mockito.Mockito.doThrow(new DuplicateKeyException("uq_departments_code"))
                .when(departments).insert(any(), eq(ACTOR_ID));

        assertThatThrownBy(() -> service.create("Computer Science", "CSE"))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }
}
