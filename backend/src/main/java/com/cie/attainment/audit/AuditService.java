package com.cie.attainment.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the application-level audit trail into the existing append-only {@code audit_logs} table.
 *
 * <p>Call this from the same transaction as the change it records. {@link Propagation#MANDATORY}
 * enforces that: an audit entry can never commit on its own while the business change rolls back.</p>
 *
 * <p>Before/after payloads are full snapshots (matching what the database row-audit trigger stores),
 * with credentials removed by {@link AuditPayloadSanitizer}. A field-level diff can be derived when
 * the audit UI is built.</p>
 */
@Service
public class AuditService {

    private static final String INSERT_AUDIT = """
            INSERT INTO audit_logs (
                institution_id, user_id, entity_name, entity_id, action_type,
                before_values, after_values, reason, ip_address, user_agent, request_id)
            VALUES (
                :institutionId, :userId, :entityName, :entityId, :actionType,
                CAST(:beforeValues AS jsonb), CAST(:afterValues AS jsonb), :reason,
                CAST(:ipAddress AS inet), :userAgent, :requestId)
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final AuditContextFactory contextFactory;
    private final AuditPayloadSanitizer sanitizer;

    public AuditService(
            NamedParameterJdbcTemplate jdbc,
            ObjectMapper objectMapper,
            AuditContextFactory contextFactory,
            AuditPayloadSanitizer sanitizer) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.contextFactory = contextFactory;
        this.sanitizer = sanitizer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            AuditAction action,
            String entityName,
            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String reason) {

        record(contextFactory.current(), action, entityName, entityId, before, after, reason);
    }

    /**
     * Records with an explicit actor context.
     *
     * <p>Used by sign-in and bootstrap, where the actor does not exist in the security context yet
     * (or is not the caller of the HTTP request). The request metadata comes from the supplied
     * context, so the row is still traceable to the request that produced it.</p>
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            AuditContext context,
            AuditAction action,
            String entityName,
            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String reason) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", context.institutionId())
                .addValue("userId", context.userId())
                .addValue("entityName", entityName)
                .addValue("entityId", entityId)
                .addValue("actionType", action.name())
                .addValue("beforeValues", toJson(before))
                .addValue("afterValues", toJson(after))
                .addValue("reason", reason)
                .addValue("ipAddress", context.ipAddress())
                .addValue("userAgent", context.userAgent())
                .addValue("requestId", context.requestId());

        jdbc.update(INSERT_AUDIT, parameters);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCreate(String entityName, UUID entityId, Map<String, Object> after) {
        record(AuditAction.INSERT, entityName, entityId, null, after, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUpdate(
            String entityName,
            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String reason) {
        record(AuditAction.UPDATE, entityName, entityId, before, after, reason);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordDelete(String entityName, UUID entityId, Map<String, Object> before) {
        record(AuditAction.DELETE, entityName, entityId, before, null, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSoftDelete(
            String entityName, UUID entityId, Map<String, Object> before, String reason) {
        record(AuditAction.SOFT_DELETE, entityName, entityId, before, null, reason);
    }

    /** Login, logout, approval, lock/unlock and similar actions that carry no field payloads. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAction(AuditAction action, String entityName, UUID entityId, String reason) {
        record(action, entityName, entityId, null, null, reason);
    }

    private String toJson(Map<String, Object> payload) {
        Map<String, Object> sanitized = sanitizer.sanitize(payload);
        if (sanitized == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(sanitized);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize an audit payload", exception);
        }
    }
}
