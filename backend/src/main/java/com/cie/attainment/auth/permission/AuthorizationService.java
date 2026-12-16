package com.cie.attainment.auth.permission;

import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.UnauthorizedException;
import java.util.Collection;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Server-side authorization: permission plus resource scope.
 *
 * <p>The caller is taken from the security context, which {@code JwtAuthenticationFilter} fills from
 * the database on every request. No method accepts a caller id or role from the client, so a request
 * cannot widen its own access. The pure matching rules in {@link #allows} are static and fully
 * unit-tested; the instance methods only add the context lookup and the denial response.</p>
 *
 * <p>Deny by default: missing authentication is {@code 401 AUTH_SESSION_EXPIRED}, a missing
 * permission or scope mismatch is {@code 403 AUTH_FORBIDDEN}. Access denials are logged with the
 * actor, permission and resource ids, never with student data.</p>
 */
@Service
public class AuthorizationService {

    public static final String DENIED_MESSAGE =
            "You do not have permission to perform this action.";

    private static final Logger log = LoggerFactory.getLogger(AuthorizationService.class);

    /** Coarse check for an endpoint that is not tied to one resource. */
    public void require(Permission permission) {
        require(permission, AccessContext.any());
    }

    public void requireInstitution(Permission permission) {
        require(permission, AccessContext.institution());
    }

    public void requireDepartment(Permission permission, UUID departmentId) {
        require(permission, AccessContext.department(departmentId));
    }

    /**
     * @param departmentId optional; when the caller knows it, a department grant is also considered
     */
    public void requireCourse(Permission permission, UUID courseId, UUID departmentId) {
        require(permission, AccessContext.course(courseId, departmentId));
    }

    /**
     * @param departmentId optional; when the caller knows it, a department grant is also considered
     */
    public void requireSection(
            Permission permission, UUID courseId, UUID sectionId, UUID departmentId) {
        require(permission, AccessContext.section(courseId, sectionId, departmentId));
    }

    public void requireSelf(Permission permission, UUID subjectUserId) {
        require(permission, AccessContext.self(subjectUserId));
    }

    public boolean isAllowed(Permission permission, AccessContext context) {
        JwtPrincipal principal = currentPrincipal();
        return allows(principal.grants(), permission, context, principal.userId());
    }

    /** The authenticated caller, loaded from the security context for this request. */
    public JwtPrincipal currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof JwtPrincipal principal) {
            return principal;
        }
        throw new UnauthorizedException(
                ErrorCode.AUTH_SESSION_EXPIRED,
                "Authentication is required to access this resource.");
    }

    public UUID currentUserId() {
        return currentPrincipal().userId();
    }

    public UUID currentInstitutionId() {
        return currentPrincipal().institutionId();
    }

    public void require(Permission permission, AccessContext context) {
        JwtPrincipal principal = currentPrincipal();
        if (allows(principal.grants(), permission, context, principal.userId())) {
            return;
        }

        log.warn(
                "Access denied for user {}: permission {} not satisfied for scope {}",
                principal.userId(),
                permission.code(),
                context);
        throw new ForbiddenException(DENIED_MESSAGE);
    }

    /**
     * Course-level read check that accepts either an assigned course/global {@code course:read:course}
     * grant or a department-level {@code course:read:department} grant (such as an HOD).
     */
    public void requireAnyCourseRead(UUID courseId, UUID departmentId) {
        requireAny(
                Permission.COURSE_READ_SCOPED,
                AccessContext.course(courseId, departmentId),
                Permission.COURSE_READ_DEPARTMENT,
                AccessContext.department(departmentId));
    }

    /** Requires either the first permission+scope or the second permission+scope. */
    public void requireAny(
            Permission firstPermission,
            AccessContext firstContext,
            Permission secondPermission,
            AccessContext secondContext) {
        JwtPrincipal principal = currentPrincipal();
        if (allows(principal.grants(), firstPermission, firstContext, principal.userId())
                || allows(principal.grants(), secondPermission, secondContext, principal.userId())) {
            return;
        }

        log.warn(
                "Access denied for user {}: neither {} ({}) nor {} ({}) satisfied",
                principal.userId(),
                firstPermission.code(),
                firstContext,
                secondPermission.code(),
                secondContext);
        throw new ForbiddenException(DENIED_MESSAGE);
    }

    /**
     * Pure authorization decision.
     *
     * @param grants      the caller's active grants, loaded from the database this request
     * @param permission  the permission the endpoint needs
     * @param context     the resource ids the permission applies to
     * @param actingUserId the authenticated caller
     */
    public static boolean allows(
            Collection<UserRoleGrant> grants,
            Permission permission,
            AccessContext context,
            UUID actingUserId) {

        if (grants == null || grants.isEmpty()) {
            return false;
        }
        return grants.stream().anyMatch(grant ->
                RolePermissionCatalog.grants(grant, permission)
                        && scopeAllows(grant, permission.requiredScope(), context, actingUserId));
    }

    private static boolean scopeAllows(
            UserRoleGrant grant,
            RequiredScope required,
            AccessContext context,
            UUID actingUserId) {

        return switch (required) {
            case ANY -> true;
            case SELF -> context.subjectUserId() != null
                    && context.subjectUserId().equals(actingUserId);
            case INSTITUTION -> grant.scopeType() == ScopeType.GLOBAL;
            case DEPARTMENT -> grant.scopeType() == ScopeType.GLOBAL
                    || (grant.scopeType() == ScopeType.DEPARTMENT
                            && same(grant.departmentId(), context.departmentId()));
            case COURSE -> switch (grant.scopeType()) {
                case GLOBAL -> true;
                case DEPARTMENT -> same(grant.departmentId(), context.departmentId());
                case COURSE -> same(grant.courseId(), context.courseId());
                // A section grant reaches the whole course, but when the request names a
                // section it must be that section. An unknown section never widens access.
                case SECTION -> same(grant.courseId(), context.courseId())
                        && (context.sectionId() == null
                                || same(grant.sectionId(), context.sectionId()));
            };
            case SECTION -> switch (grant.scopeType()) {
                case GLOBAL -> true;
                case DEPARTMENT -> same(grant.departmentId(), context.departmentId());
                case COURSE -> same(grant.courseId(), context.courseId());
                case SECTION -> same(grant.courseId(), context.courseId())
                        && same(grant.sectionId(), context.sectionId());
            };
        };
    }

    private static boolean same(UUID left, UUID right) {
        return left != null && left.equals(right);
    }
}
