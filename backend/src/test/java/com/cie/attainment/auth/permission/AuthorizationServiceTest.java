package com.cie.attainment.auth.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.UnauthorizedException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AuthorizationServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID TOKEN_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_A = UUID.randomUUID();
    private static final UUID DEPARTMENT_B = UUID.randomUUID();
    private static final UUID COURSE_A = UUID.randomUUID();
    private static final UUID COURSE_B = UUID.randomUUID();
    private static final UUID SECTION_A = UUID.randomUUID();

    private final AuthorizationService service = new AuthorizationService();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aCallerWithoutGrantsIsDenied() {
        assertThat(AuthorizationService.allows(
                List.of(), Permission.COURSE_READ, AccessContext.any(), USER_ID))
                .isFalse();
    }

    @Test
    void aRoleOnlyGetsItsOwnPermissions() {
        List<UserRoleGrant> faculty = List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_A, null));

        assertThat(AuthorizationService.allows(
                faculty, Permission.MARKS_WRITE,
                AccessContext.course(COURSE_A, DEPARTMENT_A), USER_ID))
                .isTrue();
        assertThat(AuthorizationService.allows(
                faculty, Permission.REVIEW_APPROVE,
                AccessContext.department(DEPARTMENT_A), USER_ID))
                .isFalse();
    }

    @Test
    void aCourseGrantOnlyCoversItsOwnCourse() {
        List<UserRoleGrant> faculty = List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_A, null));

        assertThat(AuthorizationService.allows(
                faculty, Permission.MARKS_WRITE,
                AccessContext.course(COURSE_B, DEPARTMENT_A), USER_ID))
                .isFalse();
    }

    @Test
    void aDepartmentGrantCoversCoursesOnlyWhenTheDepartmentIsKnown() {
        List<UserRoleGrant> reviewer = List.of(
                new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPARTMENT_A, null, null));

        assertThat(AuthorizationService.allows(
                reviewer, Permission.COURSE_READ_DEPARTMENT,
                AccessContext.course(COURSE_A, DEPARTMENT_A), USER_ID))
                .isTrue();
        assertThat(AuthorizationService.allows(
                reviewer, Permission.COURSE_READ_DEPARTMENT,
                AccessContext.course(COURSE_B, DEPARTMENT_B), USER_ID))
                .isFalse();
        assertThat(AuthorizationService.allows(
                reviewer, Permission.COURSE_READ_DEPARTMENT,
                AccessContext.course(COURSE_A, null), USER_ID))
                .isFalse();
    }

    @Test
    void aSectionGrantCoversTheWholeCourseButOnlyItsOwnSection() {
        List<UserRoleGrant> faculty = List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.SECTION, null, COURSE_A, SECTION_A));

        assertThat(AuthorizationService.allows(
                faculty, Permission.MARKS_WRITE,
                AccessContext.course(COURSE_A, null), USER_ID))
                .isTrue();
        assertThat(AuthorizationService.allows(
                faculty, Permission.MARKS_WRITE,
                AccessContext.section(COURSE_A, SECTION_A, null), USER_ID))
                .isTrue();
        assertThat(AuthorizationService.allows(
                faculty, Permission.MARKS_WRITE,
                AccessContext.section(COURSE_A, UUID.randomUUID(), null), USER_ID))
                .isFalse();
    }

    @Test
    void institutionWidePermissionsNeedAGlobalGrant() {
        List<UserRoleGrant> reviewer = List.of(
                new UserRoleGrant("HOD_REVIEWER", ScopeType.DEPARTMENT, DEPARTMENT_A, null, null));
        List<UserRoleGrant> admin = List.of(
                new UserRoleGrant("SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null));

        assertThat(AuthorizationService.allows(
                reviewer, Permission.AUDIT_READ, AccessContext.institution(), USER_ID))
                .isFalse();
        assertThat(AuthorizationService.allows(
                admin, Permission.AUDIT_READ, AccessContext.institution(), USER_ID))
                .isTrue();
    }

    @Test
    void aCourseGrantDoesNotSatisfyADepartmentScopedPermission() {
        List<UserRoleGrant> faculty = List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_A, null));

        assertThat(AuthorizationService.allows(
                faculty, Permission.REPORT_READ_DEPARTMENT,
                AccessContext.department(DEPARTMENT_A), USER_ID))
                .isFalse();
    }

    @Test
    void selfScopedPermissionsCompareTheSubjectWithTheCaller() {
        List<UserRoleGrant> student = List.of(
                new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null));

        assertThat(AuthorizationService.allows(
                student, Permission.MARKS_READ_SELF,
                AccessContext.self(USER_ID), USER_ID))
                .isTrue();
        assertThat(AuthorizationService.allows(
                student, Permission.MARKS_READ_SELF,
                AccessContext.self(UUID.randomUUID()), USER_ID))
                .isFalse();
    }

    @Test
    void aSectionGrantCannotReadSelfForAnotherUser() {
        List<UserRoleGrant> faculty = List.of(
                new UserRoleGrant("COURSE_FACULTY", ScopeType.SECTION, null, COURSE_A, SECTION_A));

        assertThat(AuthorizationService.allows(
                faculty, Permission.USER_READ_SELF,
                AccessContext.self(USER_ID), USER_ID))
                .isTrue();
        assertThat(AuthorizationService.allows(
                faculty, Permission.USER_READ_SELF,
                AccessContext.self(UUID.randomUUID()), USER_ID))
                .isFalse();
    }

    @Test
    void requireRejectsAnUnauthenticatedCallerWith401() {
        assertThatThrownBy(() -> service.require(Permission.COURSE_READ))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_SESSION_EXPIRED));
    }

    @Test
    void requireRejectsAMissingPermissionWith403() {
        authenticate(new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null));

        assertThatThrownBy(() -> service.require(Permission.MARKS_UNLOCK))
                .isInstanceOfSatisfying(ForbiddenException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_FORBIDDEN));
    }

    @Test
    void requireCourseAllowsTheMatchingFacultyAndDeniesTheOtherCourse() {
        authenticate(new UserRoleGrant("COURSE_FACULTY", ScopeType.COURSE, null, COURSE_A, null));

        service.requireCourse(Permission.MARKS_WRITE, COURSE_A, DEPARTMENT_A);

        assertThatThrownBy(() ->
                service.requireCourse(Permission.MARKS_WRITE, COURSE_B, DEPARTMENT_A))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void requireSelfDeniesAnotherUsersRecord() {
        authenticate(new UserRoleGrant("STUDENT", ScopeType.GLOBAL, null, null, null));

        service.requireSelf(Permission.USER_READ_SELF, USER_ID);

        assertThatThrownBy(() -> service.requireSelf(Permission.USER_READ_SELF, UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);
    }

    private void authenticate(UserRoleGrant... grants) {
        List<UserRoleGrant> grantList = List.of(grants);
        JwtPrincipal principal = new JwtPrincipal(
                USER_ID,
                INSTITUTION_ID,
                TOKEN_ID,
                Instant.parse("2026-12-07T11:00:00Z"),
                grantList,
                RolePermissionCatalog.effectivePermissions(grantList));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Set.of()));
    }
}
