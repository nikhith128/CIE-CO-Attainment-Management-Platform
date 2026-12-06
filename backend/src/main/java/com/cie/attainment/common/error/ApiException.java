package com.cie.attainment.common.error;

import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;

/**
 * Base class for expected, mapped failures.
 *
 * <p>Every subclass carries an {@link ErrorCode}; the code decides the HTTP status unless the
 * subclass documents an override. Unexpected exceptions are never wrapped in this type: they are
 * mapped to {@code 500 INTERNAL_ERROR} once, in {@link GlobalExceptionHandler}.</p>
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ApiErrorDetail> details;

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of(), null);
    }

    public ApiException(ErrorCode errorCode, String message, List<ApiErrorDetail> details) {
        this(errorCode, message, details, null);
    }

    public ApiException(ErrorCode errorCode, String message, List<ApiErrorDetail> details, Throwable cause) {
        super(message, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public HttpStatus status() {
        return errorCode.defaultStatus();
    }

    public List<ApiErrorDetail> details() {
        return details;
    }
}
