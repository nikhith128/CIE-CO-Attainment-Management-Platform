package com.cie.attainment.auth.identity;

/**
 * Scope attached to a role grant. Matches the {@code ck_user_role_scope} constraint in
 * {@code V2__core_identity.sql}; the allowed id column per type is validated by the database.
 */
public enum ScopeType {
    GLOBAL,
    DEPARTMENT,
    COURSE,
    SECTION
}
