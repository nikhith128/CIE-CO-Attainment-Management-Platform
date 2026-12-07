package com.cie.attainment.audit;

/**
 * Audit action values. The names must match the {@code ck_audit_logs_action} check constraint in
 * {@code V4__audit_and_survey.sql}; a new action requires a migration, not just a new constant.
 */
public enum AuditAction {
    INSERT,
    UPDATE,
    DELETE,
    SOFT_DELETE,
    LOGIN,
    LOGOUT,
    IMPORT,
    PUBLISH,
    LOCK,
    UNLOCK,
    APPROVE,
    EXPORT,
    MARKS_UPDATED,
    POLICY_ACTIVATED,
    OTHER
}
