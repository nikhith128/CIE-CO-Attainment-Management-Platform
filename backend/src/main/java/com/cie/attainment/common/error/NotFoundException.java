package com.cie.attainment.common.error;

/**
 * A requested resource does not exist, or its existence must not be revealed (HTTP 404).
 *
 * <p>Per {@code docs/10} §2.2, resources that would leak student data return 404 rather than 403
 * when the caller is not allowed to know they exist.</p>
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    public NotFoundException(String resource, Object identifier) {
        super(ErrorCode.RESOURCE_NOT_FOUND, resource + " not found: " + identifier);
    }
}
