package com.cie.attainment.auth.identity;

import java.time.Instant;
import java.util.UUID;

/** Stored {@code user_role} grant row with role name and assignment timestamp. */
public record UserRoleGrantDetail(
        UUID id,
        UUID userId,
        String roleCode,
        ScopeType scopeType,
        UUID departmentId,
        UUID courseId,
        UUID sectionId,
        Instant assignedAt) {

    public UserRoleGrant toGrant() {
        return new UserRoleGrant(roleCode, scopeType, departmentId, courseId, sectionId);
    }
}
