package com.cie.attainment.auth.permission;

import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Role to permission mapping and scope compatibility rules.
 */
public final class RolePermissionCatalog {

    private static final Map<RoleCode, Set<Permission>> BY_ROLE = build();

    private RolePermissionCatalog() {
    }

    public static Set<Permission> forRole(RoleCode role) {
        return BY_ROLE.getOrDefault(role, Set.of());
    }

    public static Set<Permission> forRoleCode(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return Set.of();
        }
        try {
            return forRole(RoleCode.valueOf(roleCode));
        } catch (IllegalArgumentException exception) {
            return Set.of();
        }
    }

    public static boolean grants(UserRoleGrant grant, Permission permission) {
        return forRoleCode(grant.roleCode()).contains(permission);
    }

    public static Set<Permission> effectivePermissions(Collection<UserRoleGrant> grants) {
        if (grants == null || grants.isEmpty()) {
            return Set.of();
        }

        EnumSet<Permission> permissions = EnumSet.noneOf(Permission.class);
        for (UserRoleGrant grant : grants) {
            for (Permission permission : forRoleCode(grant.roleCode())) {
                if (scopeCanCarry(permission.requiredScope(), grant.scopeType())) {
                    permissions.add(permission);
                }
            }
        }
        return Collections.unmodifiableSet(permissions);
    }

    public static boolean scopeCanCarry(RequiredScope required, ScopeType actual) {
        if (actual == null) {
            return false;
        }
        return switch (required) {
            case ANY, SELF -> true;
            case INSTITUTION -> actual == ScopeType.GLOBAL;
            case DEPARTMENT -> actual == ScopeType.GLOBAL || actual == ScopeType.DEPARTMENT;
            case COURSE, SECTION -> true;
        };
    }

    private static Map<RoleCode, Set<Permission>> build() {
        EnumMap<RoleCode, Set<Permission>> byRole = new EnumMap<>(RoleCode.class);

        EnumSet<Permission> admin =
                EnumSet.complementOf(EnumSet.of(
                        Permission.USER_READ_SELF,
                        Permission.MARKS_READ_SELF,
                        Permission.REPORT_READ_SELF,
                        Permission.SURVEY_RESPOND_SELF));
        byRole.put(RoleCode.SYSTEM_ADMIN, Collections.unmodifiableSet(admin));

        byRole.put(RoleCode.COURSE_FACULTY, immutable(
                Permission.INSTITUTION_READ,
                Permission.DEPARTMENT_READ,
                Permission.ACADEMIC_READ,
                Permission.COURSE_READ,
                Permission.CONFIG_READ,
                Permission.USER_READ_SELF,
                Permission.COURSE_READ_SCOPED,
                Permission.COURSE_UPDATE,
                Permission.STUDENT_READ,
                Permission.ROSTER_READ,
                Permission.ROSTER_WRITE,
                Permission.ASSESSMENT_READ,
                Permission.ASSESSMENT_MANAGE,
                Permission.ASSESSMENT_PUBLISH,
                Permission.ASSESSMENT_SUBMIT,
                Permission.MARKS_READ,
                Permission.MARKS_WRITE,
                Permission.ATTENDANCE_READ,
                Permission.ATTENDANCE_WRITE,
                Permission.MAPPING_READ,
                Permission.MAPPING_WRITE,
                Permission.CALCULATION_RUN,
                Permission.CALCULATION_READ,
                Permission.ATTAINMENT_READ,
                Permission.ACTIONPLAN_READ,
                Permission.ACTIONPLAN_WRITE,
                Permission.ACTIONPLAN_SUBMIT,
                Permission.REPORT_READ_COURSE,
                Permission.REPORT_EXPORT_COURSE,
                Permission.SURVEY_READ,
                Permission.SURVEY_MANAGE));

        byRole.put(RoleCode.HOD_REVIEWER, immutable(
                Permission.INSTITUTION_READ,
                Permission.DEPARTMENT_READ,
                Permission.ACADEMIC_READ,
                Permission.COURSE_READ,
                Permission.CONFIG_READ,
                Permission.USER_READ_SELF,
                Permission.COURSE_READ_DEPARTMENT,
                Permission.STUDENT_READ,
                Permission.ROSTER_READ,
                Permission.ASSESSMENT_READ,
                Permission.ASSESSMENT_LOCK,
                Permission.MARKS_READ,
                Permission.MARKS_UNLOCK_COURSE,
                Permission.ATTENDANCE_READ,
                Permission.MAPPING_READ,
                Permission.CALCULATION_READ,
                Permission.ATTAINMENT_READ_DEPARTMENT,
                Permission.ACTIONPLAN_READ_DEPARTMENT,
                Permission.REPORT_READ_DEPARTMENT,
                Permission.REVIEW_APPROVE,
                Permission.AUDIT_READ_DEPARTMENT,
                Permission.SURVEY_READ));

        byRole.put(RoleCode.STUDENT, immutable(
                Permission.USER_READ_SELF,
                Permission.MARKS_READ_SELF,
                Permission.REPORT_READ_SELF,
                Permission.SURVEY_RESPOND_SELF));

        return Collections.unmodifiableMap(byRole);
    }

    private static Set<Permission> immutable(Permission... permissions) {
        EnumSet<Permission> set = EnumSet.noneOf(Permission.class);
        Collections.addAll(set, permissions);
        return Collections.unmodifiableSet(set);
    }
}
