package com.cie.attainment.common.error;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes.
 *
 * <p>Codes are never localised and never change meaning. The HTTP status attached to a code is the
 * default; a specific call site may override it only where {@code docs/10} documents a different
 * status for the same business condition.</p>
 *
 * <p>Only codes owned by Member 1 and the generic catalogue are listed. Roster, marks, assessment,
 * mapping, calculation, survey, action-plan and import/export codes are added by the members who
 * own those modules.</p>
 *
 * <p>Source: {@code docs/10-API-DOCUMENTATION.md} §3.3. Additions are recorded in
 * {@code docs/decisions/ADR-002-shared-api-utilities.md}.</p>
 */
public enum ErrorCode {

    // --- Authentication and authorisation ---
    AUTH_INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    AUTH_SESSION_EXPIRED(HttpStatus.UNAUTHORIZED),
    AUTH_ACCOUNT_LOCKED(HttpStatus.UNAUTHORIZED),
    AUTH_MFA_REQUIRED(HttpStatus.UNAUTHORIZED),
    AUTH_FORBIDDEN(HttpStatus.FORBIDDEN),

    // --- Request validation ---
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    INVALID_FORMAT(HttpStatus.BAD_REQUEST),
    REQUIRED_FIELD_MISSING(HttpStatus.BAD_REQUEST),
    UNKNOWN_PROPERTY(HttpStatus.BAD_REQUEST),

    // --- Calculation policy and configuration ---
    POLICY_WEIGHTS_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),
    POLICY_THRESHOLDS_UNORDERED(HttpStatus.UNPROCESSABLE_ENTITY),
    POLICY_ALREADY_ACTIVE(HttpStatus.CONFLICT),
    POLICY_IN_USE(HttpStatus.CONFLICT),

    // --- Idempotency ---
    IDEMPOTENCY_KEY_REQUIRED(HttpStatus.BAD_REQUEST),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT),

    // --- Roster and students ---
    ROSTER_DUPLICATE_USN(HttpStatus.CONFLICT),
    ROSTER_UNKNOWN_STUDENT(HttpStatus.BAD_REQUEST),

    // --- Assessments, marks, attendance and mappings ---
    ASSESSMENT_LOCKED(HttpStatus.CONFLICT),
    ASSESSMENT_NOT_EDITABLE(HttpStatus.CONFLICT),
    ASSESSMENT_INCOMPLETE(HttpStatus.UNPROCESSABLE_ENTITY),
    MARKS_EXCEEDS_MAX(HttpStatus.UNPROCESSABLE_ENTITY),
    MARKS_NEGATIVE(HttpStatus.BAD_REQUEST),
    MARKS_INVALID_STATUS(HttpStatus.BAD_REQUEST),
    MARKS_DUPLICATE_CELL(HttpStatus.BAD_REQUEST),
    ATTENDANCE_INVALID_COUNT(HttpStatus.UNPROCESSABLE_ENTITY),
    MAPPING_INVALID_STRENGTH(HttpStatus.BAD_REQUEST),

    // --- Generic ---
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND),
    CONFLICT(HttpStatus.CONFLICT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

    // --- Framework-level statuses not named in the documented catalogue (see ADR-002) ---
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE);

    private final HttpStatus defaultStatus;

    ErrorCode(HttpStatus defaultStatus) {
        this.defaultStatus = defaultStatus;
    }

    public HttpStatus defaultStatus() {
        return defaultStatus;
    }
}
