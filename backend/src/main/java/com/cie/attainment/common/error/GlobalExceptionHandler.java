package com.cie.attainment.common.error;

import com.cie.attainment.common.correlation.CorrelationId;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * The single place where exceptions become the {@link ApiError} envelope.
 *
 * <p>Controllers and services never build error responses. Expected failures are thrown as
 * {@link ApiException} subclasses; framework exceptions are mapped here; anything else becomes a
 * generic {@code 500 INTERNAL_ERROR} with the correlation ID and no internal detail.</p>
 *
 * <p>Source: {@code docs/08-BACKEND-ARCHITECTURE.md} §8, {@code docs/10-API-DOCUMENTATION.md} §3.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String UNEXPECTED_MESSAGE =
            "An unexpected error occurred. Quote the correlation ID when contacting support.";

    // --- Domain exceptions -------------------------------------------------

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(
            ApiException exception, HttpServletRequest request) {

        if (exception.status().is5xxServerError()) {
            log.error("Mapped server error {} on {}",
                    exception.errorCode(), request.getRequestURI(), exception);
        } else {
            log.debug("Mapped error {} on {}", exception.errorCode(), request.getRequestURI());
        }
        ResponseEntity<ApiError> response = build(
                exception.errorCode(), exception.status(), exception.getMessage(),
                exception.details(), request);
        if (exception instanceof RateLimitException rateLimited) {
            return ResponseEntity.status(exception.status())
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(rateLimited.retryAfterSeconds()))
                    .body(response.getBody());
        }
        return response;
    }

    // --- Request validation ------------------------------------------------

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleBeanValidation(
            MethodArgumentNotValidException exception, HttpServletRequest request) {

        List<ApiErrorDetail> details = exception.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toDetail)
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST,
                "One or more fields are invalid.", details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> handleMethodValidation(
            HandlerMethodValidationException exception, HttpServletRequest request) {

        List<ApiErrorDetail> details = exception.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new ApiErrorDetail(
                                parameterName(result.getMethodParameter().getParameterName()),
                                ErrorCode.INVALID_FORMAT.name(),
                                error.getDefaultMessage(),
                                null)))
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST,
                "One or more parameters are invalid.", details, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(
            ConstraintViolationException exception, HttpServletRequest request) {

        List<ApiErrorDetail> details = exception.getConstraintViolations().stream()
                .map(violation -> new ApiErrorDetail(
                        violation.getPropertyPath().toString(),
                        ErrorCode.INVALID_FORMAT.name(),
                        violation.getMessage(),
                        violation.getInvalidValue()))
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST,
                "One or more values are invalid.", details, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(
            HttpMessageNotReadableException exception, HttpServletRequest request) {

        if (exception.getMostSpecificCause() instanceof UnrecognizedPropertyException unreadable) {
            String property = unreadable.getPropertyName();
            return build(ErrorCode.UNKNOWN_PROPERTY, HttpStatus.BAD_REQUEST,
                    "The request contains an unknown property.",
                    List.of(new ApiErrorDetail(property, ErrorCode.UNKNOWN_PROPERTY.name(),
                            "Property '" + property + "' is not allowed.", null)),
                    request);
        }
        return build(ErrorCode.INVALID_FORMAT, HttpStatus.BAD_REQUEST,
                "The request body is malformed or unreadable.", List.of(), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(
            MissingServletRequestParameterException exception, HttpServletRequest request) {

        String parameter = exception.getParameterName();
        return build(ErrorCode.REQUIRED_FIELD_MISSING, HttpStatus.BAD_REQUEST,
                "A required request parameter is missing.",
                List.of(new ApiErrorDetail(parameter, ErrorCode.REQUIRED_FIELD_MISSING.name(),
                        "Parameter '" + parameter + "' is required.", null)),
                request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception, HttpServletRequest request) {

        String parameter = exception.getName();
        return build(ErrorCode.INVALID_FORMAT, HttpStatus.BAD_REQUEST,
                "A request parameter has an invalid value.",
                List.of(new ApiErrorDetail(parameter, ErrorCode.INVALID_FORMAT.name(),
                        "Parameter '" + parameter + "' has an invalid value.", null)),
                request);
    }

    // --- Framework-level mappings ------------------------------------------

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(
            AccessDeniedException exception, HttpServletRequest request) {

        // A method-security denial is thrown from the controller invocation, so it reaches this
        // advice before ExceptionTranslationFilter would see it. Map it explicitly instead of
        // letting the generic fallback turn a 403 into a 500.
        return build(ErrorCode.AUTH_FORBIDDEN, HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action.", List.of(), request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception, HttpServletRequest request) {

        String method = Objects.requireNonNullElse(exception.getMethod(), request.getMethod());
        return build(ErrorCode.METHOD_NOT_ALLOWED, HttpStatus.METHOD_NOT_ALLOWED,
                "HTTP method " + method + " is not supported for this resource.", List.of(), request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleUnsupportedMediaType(
            HttpMediaTypeNotSupportedException exception, HttpServletRequest request) {

        return build(ErrorCode.UNSUPPORTED_MEDIA_TYPE, HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "The request content type is not supported.", List.of(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResourceFound(
            NoResourceFoundException exception, HttpServletRequest request) {

        return build(ErrorCode.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND,
                "Resource not found.", List.of(), request);
    }

    // --- Fallback ----------------------------------------------------------

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(
            Exception exception, HttpServletRequest request) {

        log.error("Unhandled error on {}", request.getRequestURI(), exception);
        return build(ErrorCode.INTERNAL_ERROR, HttpStatus.INTERNAL_SERVER_ERROR,
                UNEXPECTED_MESSAGE, List.of(), request);
    }

    // --- Helpers -----------------------------------------------------------

    private static ApiErrorDetail toDetail(FieldError fieldError) {
        boolean missing = "NotNull".equals(fieldError.getCode())
                || "NotBlank".equals(fieldError.getCode())
                || "NotEmpty".equals(fieldError.getCode());
        ErrorCode detailCode = missing
                ? ErrorCode.REQUIRED_FIELD_MISSING
                : ErrorCode.INVALID_FORMAT;
        return new ApiErrorDetail(
                fieldError.getField(),
                detailCode.name(),
                fieldError.getDefaultMessage(),
                fieldError.getRejectedValue());
    }

    private static String parameterName(String name) {
        return name == null || name.isBlank() ? "parameter" : name;
    }

    private ResponseEntity<ApiError> build(
            ErrorCode code,
            HttpStatus status,
            String message,
            List<ApiErrorDetail> details,
            HttpServletRequest request) {

        ApiError body = new ApiError(
                Instant.now(),
                status.value(),
                code.name(),
                message,
                details,
                CorrelationId.of(request),
                request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }
}
