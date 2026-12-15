package com.cie.attainment.common.error;

import java.util.List;

/**
 * The request conflicts with the current state of the resource (HTTP 409): duplicates, optimistic
 * locking failures, an already-approved version, and similar conditions.
 */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }

    public ConflictException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public ConflictException(String message, List<ApiErrorDetail> details) {
        super(ErrorCode.CONFLICT, message, details);
    }
}
