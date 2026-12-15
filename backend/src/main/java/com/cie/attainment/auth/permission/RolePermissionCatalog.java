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
 *
 * <p>{@code docs/08} §5.3 asks for the mapping to be seeded rather than hard-coded in controllers.
 * Until the permission-management feature exists there is no permission table in the provisional
 * schema, so the mapping lives here as one immutable, testable catalogue; controllers only ever call
 * {@link AuthorizationService}. ADR-005 records this interim choice and the migration path.</p>
 *
 * <p>Permutations are explicit. There is no string wildcard: an unknown role grants nothing, and a
 * permission must be listed in the role's set to be granted.</p>
 */
public final class RolePermissionCatalog {

    private static final Map<RoleCode, Set<Permission>> BY_ROLE = build();

    private RolePermissionCatalog() {
    }

    /** Permissions held by a role, regardless of the grant's scope. */
    public static Set<Permission> forRole(RoleCode role) {
        return BY_ROLE.getOrDefault(role, Set.of());
    }

    /**
     * Permissions held by a stored role name. An unrecognised name grants nothing, so a stale or
     * misspelled role row cannot widen access.
     */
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

    /** Whether one grant carries a permission, ignoring the grant's scope. */
    public static boolean grants(UserRoleGrant grant, Permission permission) {
        return forRoleCode(grant.roleCode()).contains(permission);
    }

    /**
     * The union of permissions across a user's active grants, keeping only permissions whose
     * required breadth the grant can supply. Used for {@code /api/me} and for the authorities placed
     * in the security context; the per-resource identity check happens later in
     * {@link AuthorizationService}.
     */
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

    /**
     * Whether a grant at {@code actual} breadth can carry a permission that needs {@code required}.
     *
     * <p>{@link RequiredScope#SELF} is structurally possible for any grant because the subject is
     * not known here; {@link AuthorizationService} still compares the subject before allowing it.</p>
     */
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

        // The administrator may do anything the platform exposes. Self-only codes are redundant for
        // an institution-wide account and are deliberately left out.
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
                Permission.ATTAINMENT_READ,
                Permission.ACTIONPLAN_SUBMIT,
                Permission.REPORT_EXPORT_COURSE));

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
                Permission.ATTAINMENT_READ_DEPARTMENT,
                Permission.REPORT_READ_DEPARTMENT,
                Permission.REVIEW_APPROVE,
                Permission.AUDIT_READ_DEPARTMENT));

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
