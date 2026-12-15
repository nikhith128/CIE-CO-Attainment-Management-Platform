package com.cie.attainment.audit;

import java.time.Instant;
import java.util.UUID;

/** Read model for a row in {@code audit_logs}. */
public record AuditLogEntry(
        UUID id,
        UUID institutionId,
        UUID userId,
        Instant occurredAt,
        String entityName,
        UUID entityId,
        AuditAction actionType,
        String beforeValuesJson,
        String afterValuesJson,
        String reason,
        String ipAddress,
        String userAgent,
        String requestId) {
}
