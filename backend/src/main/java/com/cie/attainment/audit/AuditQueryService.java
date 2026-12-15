package com.cie.attainment.audit;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.auth.permission.RolePermissionCatalog;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ValidationException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scope-checked audit trail query service (FR-AUDIT-002).
 *
 * <p>Institution-wide readers ({@code audit:read:institution}) can query across the whole
 * institution; department readers ({@code audit:read:department}) are restricted to their
 * authorized department(s).</p>
 */
@Service
public class AuditQueryService {

    private final AuditLogRepository auditLogs;
    private final AuthorizationService authorization;

    public AuditQueryService(AuditLogRepository auditLogs, AuthorizationService authorization) {
        this.auditLogs = auditLogs;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntry> search(
            UUID departmentId,
            String entityName,
            UUID entityId,
            UUID userId,
            AuditAction actionType,
            Instant from,
            Instant to,
            Pageable pageable) {

        if (from != null && to != null && to.isBefore(from)) {
            throw new ValidationException("to", "to timestamp must not be before from.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        List<UUID> departmentScope = resolveDepartmentScope(departmentId);

        return auditLogs.findPage(
                institutionId,
                departmentScope,
                entityName,
                entityId,
                userId,
                actionType,
                from,
                to,
                pageable);
    }

    private List<UUID> resolveDepartmentScope(UUID requestedDepartmentId) {
        if (authorization.isAllowed(Permission.AUDIT_READ, AccessContext.institution())) {
            return requestedDepartmentId == null ? null : List.of(requestedDepartmentId);
        }

        if (requestedDepartmentId != null) {
            authorization.requireDepartment(Permission.AUDIT_READ_DEPARTMENT, requestedDepartmentId);
            return List.of(requestedDepartmentId);
        }

        JwtPrincipal principal = authorization.currentPrincipal();
        List<UUID> departmentIds = principal.grants().stream()
                .filter(grant -> RolePermissionCatalog.grants(grant, Permission.AUDIT_READ_DEPARTMENT))
                .filter(grant -> grant.scopeType() == ScopeType.DEPARTMENT && grant.departmentId() != null)
                .map(UserRoleGrant::departmentId)
                .distinct()
                .toList();

        if (departmentIds.isEmpty()) {
            // Triggers standard 403 AUTH_FORBIDDEN log & response.
            authorization.requireDepartment(Permission.AUDIT_READ_DEPARTMENT, null);
        }
        return departmentIds;
    }
}
