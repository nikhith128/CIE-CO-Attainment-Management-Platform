package com.cie.attainment.auth.permission;

import static org.assertj.core.api.Assertions.assertThat;

import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RolePermissionCatalogTest {

    @Test
    void anUnknownRoleGrantsNothing() {
        assertThat(RolePermissionCatalog.forRoleCode("NOT_A_ROLE")).isEmpty();
        assertThat(RolePermissionCatalog.forRoleCode(null)).isEmpty();
        assertThat(RolePermissionCatalog.forRoleCode(" ")).isEmpty();
    }

    @Test
    void everyRoleHasAtLeastTheSelfAndReferencePermissionsItNeeds() {
        assertThat(RolePermissionCatalog.forRole(RoleCode.STUDENT))
                .contains(Permission.USER_READ_SELF, Permission.MARKS_READ_SELF);
        assertThat(RolePermissionCatalog.forRole(RoleCode.COURSE_FACULTY))
                .contains(Permission.MARKS_WRITE, Permission.CALCULATION_RUN);
        assertThat(RolePermissionCatalog.forRole(RoleCode.HOD_REVIEWER))
                .contains(Permission.REVIEW_APPROVE)
                .doesNotContain(Permission.MARKS_WRITE);
        assertThat(RolePermissionCatalog.forRole(RoleCode.SYSTEM_ADMIN))
                .contains(Permission.INSTITUTION_MANAGE, Permission.MARKS_UNLOCK);
    }

    @Test
    void scopeCompatibilityFollowsTheDocumentedBreadth() {
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.ANY, ScopeType.SECTION)).isTrue();
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.INSTITUTION, ScopeType.GLOBAL))
                .isTrue();
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.INSTITUTION, ScopeType.DEPARTMENT))
                .isFalse();
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.DEPARTMENT, ScopeType.DEPARTMENT))
                .isTrue();
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.DEPARTMENT, ScopeType.COURSE))
                .isFalse();
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.SELF, ScopeType.COURSE)).isTrue();
        assertThat(RolePermissionCatalog.scopeCanCarry(RequiredScope.COURSE, null)).isFalse();
    }

    @Test
    void effectivePermissionsDropCodesTheGrantScopeCannotCarry() {
        UserRoleGrant sectionGrant =
                new UserRoleGrant("HOD_REVIEWER", ScopeType.SECTION, null, null, null);

        Set<Permission> permissions = RolePermissionCatalog.effectivePermissions(List.of(sectionGrant));

        assertThat(permissions)
                .contains(Permission.COURSE_READ, Permission.USER_READ_SELF)
                .doesNotContain(Permission.REVIEW_APPROVE, Permission.REPORT_READ_DEPARTMENT);
    }

    @Test
    void effectivePermissionsAreTheUnionOfGrants() {
        UserRoleGrant faculty = new UserRoleGrant(
                "COURSE_FACULTY", ScopeType.COURSE, null, null, null);
        UserRoleGrant reviewer = new UserRoleGrant(
                "HOD_REVIEWER", ScopeType.DEPARTMENT, null, null, null);

        Set<Permission> permissions =
                RolePermissionCatalog.effectivePermissions(List.of(faculty, reviewer));

        assertThat(permissions)
                .contains(Permission.MARKS_WRITE, Permission.REVIEW_APPROVE)
                .doesNotContain(Permission.INSTITUTION_MANAGE);
    }

    @Test
    void noGrantsGrantsNothing() {
        assertThat(RolePermissionCatalog.effectivePermissions(List.of())).isEmpty();
        assertThat(RolePermissionCatalog.effectivePermissions(null)).isEmpty();
    }
}
