package com.cie.attainment.common.error;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes.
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

    // --- Calculation engine and attainment ---
    CALCULATION_ALREADY_RUNNING(HttpStatus.CONFLICT),
    CALCULATION_INPUT_STALE(HttpStatus.CONFLICT),
    CALCULATION_POLICY_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),
    CALCULATION_FAILED(HttpStatus.UNPROCESSABLE_ENTITY),
    CO_NOT_IN_COURSE(HttpStatus.UNPROCESSABLE_ENTITY),
    CHOICE_GROUP_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),
    MAPPING_INCOMPLETE(HttpStatus.UNPROCESSABLE_ENTITY),

    // --- Action plans, reporting and surveys ---
    ACTION_PLAN_STATE_INVALID(HttpStatus.CONFLICT),
    ACTION_PLAN_SELF_REVIEW_FORBIDDEN(HttpStatus.FORBIDDEN),
    EXPORT_JOB_FAILED(HttpStatus.UNPROCESSABLE_ENTITY),
    EXPORT_LINK_EXPIRED(HttpStatus.GONE),
    SURVEY_CLOSED(HttpStatus.CONFLICT),
    SURVEY_NOT_PUBLISHED(HttpStatus.CONFLICT),
    SURVEY_DUPLICATE_RESPONSE(HttpStatus.CONFLICT),
    SURVEY_QUESTION_INVALID(HttpStatus.BAD_REQUEST),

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
