package com.cie.attainment.common.error;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * The caller is authenticated but not permitted to perform the action (HTTP 403).
 *
 * <p>Where revealing the resource's existence would leak data, callers must throw
 * {@link NotFoundException} instead.</p>
 */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(ErrorCode.AUTH_FORBIDDEN, message);
    }

    public ForbiddenException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public ForbiddenException(String message, List<ApiErrorDetail> details) {
        super(ErrorCode.AUTH_FORBIDDEN, message, details);
    }
}
