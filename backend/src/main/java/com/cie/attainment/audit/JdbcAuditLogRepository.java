package com.cie.attainment.audit;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC read repository over {@code audit_logs}. */
@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {

    private static final String COLUMNS = """
            al.id, al.institution_id, al.user_id, al.occurred_at, al.entity_name, al.entity_id,
            al.action_type, al.before_values::text AS before_values,
            al.after_values::text AS after_values, al.reason,
            host(al.ip_address) AS ip_address, al.user_agent, al.request_id
            """;

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "al.id",
            "occurredAt", "al.occurred_at",
            "entityName", "al.entity_name",
            "actionType", "al.action_type");

    private static final RowMapper<AuditLogEntry> ROW_MAPPER = JdbcAuditLogRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAuditLogRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<AuditLogEntry> findPage(
            UUID institutionId,
            Collection<UUID> allowedDepartmentIds,
            String entityName,
            UUID entityId,
            UUID userId,
            AuditAction actionType,
            Instant from,
            Instant to,
            Pageable pageable) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder fromWhere = new StringBuilder(
                " FROM audit_logs al"
                        + " LEFT JOIN users u ON u.id = al.user_id"
                        + " WHERE al.institution_id = :institutionId");

        if (allowedDepartmentIds != null) {
            List<String> deptTextIds = allowedDepartmentIds.stream().map(UUID::toString).toList();
            params.addValue("deptIds", allowedDepartmentIds);
            params.addValue("deptTextIds", deptTextIds);
            fromWhere.append("""
                     AND (
                        u.department_id IN (:deptIds)
                        OR al.after_values ->> 'departmentId' IN (:deptTextIds)
                        OR al.before_values ->> 'departmentId' IN (:deptTextIds))""");
        }
        if (entityName != null && !entityName.isBlank()) {
            params.addValue("entityName", entityName.strip());
            fromWhere.append(" AND al.entity_name = :entityName");
        }
        if (entityId != null) {
            params.addValue("entityId", entityId);
            fromWhere.append(" AND al.entity_id = :entityId");
        }
        if (userId != null) {
            params.addValue("userId", userId);
            fromWhere.append(" AND al.user_id = :userId");
        }
        if (actionType != null) {
            params.addValue("actionType", actionType.name());
            fromWhere.append(" AND al.action_type = :actionType");
        }
        if (from != null) {
            params.addValue("fromTime", Timestamp.from(from));
            fromWhere.append(" AND al.occurred_at >= :fromTime");
        }
        if (to != null) {
            params.addValue("toTime", Timestamp.from(to));
            fromWhere.append(" AND al.occurred_at <= :toTime");
        }

        String sql = "SELECT " + COLUMNS + fromWhere
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<AuditLogEntry> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + fromWhere, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    private static AuditLogEntry mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new AuditLogEntry(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("user_id", UUID.class),
                instant(rs, "occurred_at"),
                rs.getString("entity_name"),
                rs.getObject("entity_id", UUID.class),
                AuditAction.valueOf(rs.getString("action_type")),
                rs.getString("before_values"),
                rs.getString("after_values"),
                rs.getString("reason"),
                rs.getString("ip_address"),
                rs.getString("user_agent"),
                rs.getString("request_id"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
