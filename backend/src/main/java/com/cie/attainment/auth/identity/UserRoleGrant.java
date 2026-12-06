package com.cie.attainment.auth.identity;

import java.util.UUID;

/**
 * A role grant projected for authorization decisions.
 *
 * @param roleCode     role name, e.g. {@code COURSE_FACULTY}
 * @param scopeType    scope kind
 * @param departmentId set for {@code DEPARTMENT} grants
 * @param courseId     set for {@code COURSE} and {@code SECTION} grants
 * @param sectionId    set for {@code SECTION} grants
 */
public record UserRoleGrant(
        String roleCode,
        ScopeType scopeType,
        UUID departmentId,
        UUID courseId,
        UUID sectionId) {

    /** The single identifier that describes this grant's scope. */
    public UUID scopeId() {
        return switch (scopeType) {
            case GLOBAL -> null;
            case DEPARTMENT -> departmentId;
            case COURSE -> courseId;
            case SECTION -> sectionId;
        };
    }
}
