package com.cie.attainment.audit;

import java.util.UUID;

/**
 * Request-scoped facts attached to every audit row.
 *
 * <p>{@code requestId} is the correlation ID, so an audit entry can be joined to the log lines and
 * the client-reported error of the request that caused it.</p>
 */
public record AuditContext(
        UUID institutionId,
        UUID userId,
        String ipAddress,
        String userAgent,
        String requestId) {
}
