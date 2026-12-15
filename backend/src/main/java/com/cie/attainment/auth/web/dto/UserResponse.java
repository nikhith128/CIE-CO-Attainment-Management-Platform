package com.cie.attainment.auth.web.dto;

import com.cie.attainment.auth.UserManagementService.UserWithGrants;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserProfile;
import com.cie.attainment.auth.identity.UserRoleGrantDetail;
import com.cie.attainment.auth.identity.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** User administration response DTO (never exposes password hash). */
public record UserResponse(
        UUID id,
        UUID institutionId,
        UUID departmentId,
        String fullName,
        String email,
        String phone,
        UserStatus status,
        boolean mfaEnabled,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt,
        List<RoleGrantView> roles) {

    public record RoleGrantView(
            UUID id,
            String role,
            ScopeType scopeType,
            UUID departmentId,
            UUID courseId,
            UUID sectionId,
            Instant assignedAt) {

        public static RoleGrantView from(UserRoleGrantDetail detail) {
            return new RoleGrantView(
                    detail.id(),
                    detail.roleCode(),
                    detail.scopeType(),
                    detail.departmentId(),
                    detail.courseId(),
                    detail.sectionId(),
                    detail.assignedAt());
        }
    }

    public static UserResponse from(UserWithGrants userWithGrants) {
        UserProfile user = userWithGrants.user();
        List<RoleGrantView> roleViews = userWithGrants.grants().stream()
                .map(RoleGrantView::from)
                .toList();
        return new UserResponse(
                user.id(),
                user.institutionId(),
                user.departmentId(),
                user.fullName(),
                user.email(),
                user.phone(),
                user.status(),
                user.mfaEnabled(),
                user.lastLoginAt(),
                user.createdAt(),
                user.updatedAt(),
                roleViews);
    }
}
