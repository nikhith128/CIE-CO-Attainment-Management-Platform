package com.cie.attainment.auth.permission;

import java.util.Objects;
import java.util.UUID;

/**
 * The resource identity a scope check needs.
 *
 * <p>Only the fields relevant to the permission's {@link RequiredScope} are read:
 * department checks use {@code departmentId}, course checks use {@code courseId} (and
 * {@code departmentId} for a department grant), section checks use all three, and self checks use
 * {@code subjectUserId}. A missing id never widens access: a department grant cannot authorise a
 * course when the course's department is unknown.</p>
 */
public record AccessContext(
        UUID departmentId, UUID courseId, UUID sectionId, UUID subjectUserId) {

    /** Any active grant is enough; used by the unscoped reference-data permissions. */
    public static AccessContext any() {
        return new AccessContext(null, null, null, null);
    }

    /** Institution-wide check: only {@code GLOBAL} grants qualify. */
    public static AccessContext institution() {
        return any();
    }

    public static AccessContext department(UUID departmentId) {
        return new AccessContext(
                Objects.requireNonNull(departmentId, "departmentId"), null, null, null);
    }

    /** @param departmentId optional; when unknown, department grants are not considered */
    public static AccessContext course(UUID courseId, UUID departmentId) {
        return new AccessContext(
                departmentId, Objects.requireNonNull(courseId, "courseId"), null, null);
    }

    /** @param departmentId optional; when unknown, department grants are not considered */
    public static AccessContext section(UUID courseId, UUID sectionId, UUID departmentId) {
        return new AccessContext(
                departmentId,
                Objects.requireNonNull(courseId, "courseId"),
                Objects.requireNonNull(sectionId, "sectionId"),
                null);
    }

    public static AccessContext self(UUID subjectUserId) {
        return new AccessContext(
                null, null, null, Objects.requireNonNull(subjectUserId, "subjectUserId"));
    }
}
