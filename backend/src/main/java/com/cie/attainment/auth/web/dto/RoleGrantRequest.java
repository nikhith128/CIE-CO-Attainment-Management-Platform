package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.UserManagementService.RoleAssignmentCommand;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** One role-and-scope assignment in user create / role replacement requests. */
public record RoleGrantRequest(
        @NotNull(message = "role is required.")
        RoleCode role,

        @NotNull(message = "scopeType is required.")
        ScopeType scopeType,

        UUID departmentId,
        UUID courseId,
        UUID sectionId) {

    public RoleAssignmentCommand toCommand() {
        return new RoleAssignmentCommand(role, scopeType, departmentId, courseId, sectionId);
    }
}
