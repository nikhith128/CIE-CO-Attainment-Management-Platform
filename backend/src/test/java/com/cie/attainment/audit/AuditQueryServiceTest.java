package com.cie.attainment.audit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ValidationException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class AuditQueryServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    @Mock private AuditLogRepository auditLogs;
    @Mock private AuthorizationService authorization;

    private AuditQueryService service;

    @BeforeEach
    void setUp() {
        service = new AuditQueryService(auditLogs, authorization);
    }

    @Test
    void adminQueriesWholeInstitutionWithoutDepartmentFilter() {
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.isAllowed(Permission.AUDIT_READ, AccessContext.institution())).thenReturn(true);
        Pageable pageable = PageRequest.of(0, 20);
        when(auditLogs.findPage(eq(INST_ID), isNull(), any(), any(), any(), any(), any(), any(), eq(pageable)))
                .thenReturn(Page.empty());

        service.search(null, "courses", null, null, null, null, null, pageable);

        verify(auditLogs).findPage(INST_ID, null, "courses", null, null, null, null, null, pageable);
    }

    @Test
    void hodIsRestrictedToDepartmentScope() {
        when(authorization.currentInstitutionId()).thenReturn(INST_ID);
        when(authorization.isAllowed(Permission.AUDIT_READ, AccessContext.institution())).thenReturn(false);
        when(authorization.currentPrincipal()).thenReturn(new JwtPrincipal(
                USER_ID,
                INST_ID,
                UUID.randomUUID(),
                Instant.now().plusSeconds(600),
                List.of(new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPT_ID, null, null)),
                Set.of(Permission.AUDIT_READ_DEPARTMENT)));
        Pageable pageable = PageRequest.of(0, 20);
        when(auditLogs.findPage(eq(INST_ID), eq(List.of(DEPT_ID)), any(), any(), any(), any(), any(), any(), eq(pageable)))
                .thenReturn(Page.empty());

        service.search(null, null, null, null, null, null, null, pageable);

        verify(auditLogs).findPage(
                INST_ID, List.of(DEPT_ID), null, null, null, null, null, null, pageable);
    }

    @Test
    void rejectsInvertedDateRange() {
        Instant from = Instant.parse("2026-12-15T12:00:00Z");
        Instant to = Instant.parse("2026-12-15T11:00:00Z");

        assertThatThrownBy(() -> service.search(
                null, null, null, null, null, from, to, PageRequest.of(0, 20)))
                .isInstanceOf(ValidationException.class);
    }
}
