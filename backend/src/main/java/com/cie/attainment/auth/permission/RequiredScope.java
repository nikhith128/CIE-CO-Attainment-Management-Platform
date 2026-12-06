package com.cie.attainment.auth.permission;

/**
 * The breadth a permission needs from a role grant.
 *
 * <p>This is deliberately separate from {@link com.cie.attainment.auth.identity.ScopeType}: a grant
 * says how wide it is, a permission says how wide it must be. The check in
 * {@link RolePermissionCatalog} and {@link AuthorizationService} is what connects the two.</p>
 */
public enum RequiredScope {

    /**
     * Any active grant is enough. Used by the unscoped read codes in {@code docs/10} §6.2
     * ({@code institution:read}, {@code department:read}, {@code academic:read}, {@code course:read},
     * {@code config:read}), which every role needs for reference data and dropdowns.
     */
    ANY,

    /** Institution-wide: only a {@code GLOBAL} grant satisfies it. */
    INSTITUTION,

    /** One or more departments: a {@code GLOBAL} or matching {@code DEPARTMENT} grant. */
    DEPARTMENT,

    /** One course offering: a matching {@code COURSE}, {@code SECTION} or department grant. */
    COURSE,

    /** A particular section inside a course. */
    SECTION,

    /** The caller's own records. The subject id is compared at check time. */
    SELF
}
