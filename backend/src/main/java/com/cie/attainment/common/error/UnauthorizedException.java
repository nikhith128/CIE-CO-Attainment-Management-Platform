package com.cie.attainment.common.error;

import org.springframework.http.HttpStatus;

/**
 * The request could not be authenticated (HTTP 401).
 *
 * <p>The specific {@link ErrorCode} distinguishes invalid credentials, an expired session, a locked
 * account and a pending MFA challenge.</p>
 */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        this(ErrorCode.AUTH_SESSION_EXPIRED, message);
    }

    public UnauthorizedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
        if (errorCode.defaultStatus() != HttpStatus.UNAUTHORIZED) {
            throw new IllegalArgumentException("UnauthorizedException requires a 401 error code");
        }
    }
}
