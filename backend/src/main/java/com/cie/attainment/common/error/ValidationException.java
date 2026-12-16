package com.cie.attainment.common.error;

import java.util.List;

/**
 * Request input failed validation (HTTP 400).
 *
 * <p>Use for malformed parameters and field-level problems. Business-rule rejections that are
 * syntactically valid belong in {@link PolicyException} or {@link ApiException} with a 422 code.</p>
 */
public class ValidationException extends ApiException {

    public ValidationException(String field, String message) {
        this(message, List.of(new ApiErrorDetail(
                field, ErrorCode.INVALID_FORMAT.name(), message, null)));
    }

    public ValidationException(ErrorCode errorCode, String field, String message) {
        super(errorCode, message, List.of(new ApiErrorDetail(
                field, errorCode.name(), message, null)));
    }

    public ValidationException(String message, List<ApiErrorDetail> details) {
        super(ErrorCode.VALIDATION_FAILED, message, details);
    }
}
