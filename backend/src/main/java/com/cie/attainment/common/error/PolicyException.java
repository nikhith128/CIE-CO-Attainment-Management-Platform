package com.cie.attainment.common.error;

import java.util.List;

/**
 * A calculation policy or configuration version is invalid, already active, or in use.
 *
 * <p>The concrete {@link ErrorCode} decides whether the response is 422 (invalid contents) or 409
 * (state conflict). No attainment formula is evaluated here: this type only carries configuration
 * validation failures.</p>
 */
public class PolicyException extends ApiException {

    public PolicyException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public PolicyException(ErrorCode errorCode, String message, List<ApiErrorDetail> details) {
        super(errorCode, message, details);
    }
}
