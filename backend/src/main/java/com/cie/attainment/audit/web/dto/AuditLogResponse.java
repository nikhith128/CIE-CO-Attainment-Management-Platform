package com.cie.attainment.audit.web.dto;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditLogEntry;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;

/** Audit log response DTO. */
public record AuditLogResponse(
        UUID id,
        UUID institutionId,
        UUID userId,
        Instant occurredAt,
        String entityName,
        UUID entityId,
        AuditAction actionType,
        JsonNode beforeValues,
        JsonNode afterValues,
        String reason,
        String ipAddress,
        String userAgent,
        String requestId) {

    public static AuditLogResponse from(AuditLogEntry entry, ObjectMapper objectMapper) {
        return new AuditLogResponse(
                entry.id(),
                entry.institutionId(),
                entry.userId(),
                entry.occurredAt(),
                entry.entityName(),
                entry.entityId(),
                entry.actionType(),
                parseJson(entry.beforeValuesJson(), objectMapper),
                parseJson(entry.afterValuesJson(), objectMapper),
                entry.reason(),
                entry.ipAddress(),
                entry.userAgent(),
                entry.requestId());
    }

    private static JsonNode parseJson(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException exception) {
            return objectMapper.getNodeFactory().textNode(json);
        }
    }
}
