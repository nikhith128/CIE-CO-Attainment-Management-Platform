package com.cie.attainment.calculation;

import com.cie.attainment.common.persistence.SqlSort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation over {@code calculation_runs}.
 */
@Repository
public class JdbcCalculationRunRepository implements CalculationRunRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private static final String COLUMNS =
            "id, course_id, policy_version_id, run_type, status, is_current, input_hash,"
                    + " supersedes_run_id, triggered_by, trigger_reason, student_count,"
                    + " error_code, error_message, started_at, completed_at,"
                    + " trace_json::text AS trace_json_text, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "createdAt", "created_at",
            "completedAt", "completed_at",
            "status", "status",
            "runType", "run_type");

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<CalculationRun> rowMapper;

    public JdbcCalculationRunRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.rowMapper = this::mapRow;
    }

    @Override
    public Page<CalculationRun> findPageByCourse(UUID courseId, Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("courseId", courseId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String where = " FROM calculation_runs WHERE course_id = :courseId";
        List<CalculationRun> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                params,
                rowMapper);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<CalculationRun> findById(UUID courseId, UUID runId) {
        List<CalculationRun> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM calculation_runs WHERE course_id = :courseId AND id = :id",
                new MapSqlParameterSource("courseId", courseId).addValue("id", runId),
                rowMapper);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<CalculationRun> findCurrentOrLatestUsable(UUID courseId) {
        List<CalculationRun> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM calculation_runs"
                        + " WHERE course_id = :courseId"
                        + "   AND status IN ('SUCCEEDED', 'STALE')"
                        + " ORDER BY is_current DESC, created_at DESC, id ASC"
                        + " LIMIT 1",
                new MapSqlParameterSource("courseId", courseId),
                rowMapper);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<CalculationRun> findCurrentSucceeded(UUID courseId) {
        List<CalculationRun> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM calculation_runs"
                        + " WHERE course_id = :courseId AND is_current = true AND status = 'SUCCEEDED'"
                        + " LIMIT 1",
                new MapSqlParameterSource("courseId", courseId),
                rowMapper);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsActiveRun(UUID courseId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM calculation_runs"
                        + " WHERE course_id = :courseId AND status IN ('QUEUED', 'RUNNING')",
                new MapSqlParameterSource("courseId", courseId),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public List<UUID> findDistinctCourseIdsForInstitution(UUID institutionId) {
        return jdbc.query(
                "SELECT DISTINCT c.id FROM courses c"
                        + " JOIN departments d ON d.id = c.department_id"
                        + " WHERE d.institution_id = :institutionId"
                        + "   AND c.deleted_at IS NULL"
                        + "   AND d.deleted_at IS NULL"
                        + "   AND EXISTS ("
                        + "       SELECT 1 FROM calculation_runs r"
                        + "       WHERE r.course_id = c.id AND r.status IN ('SUCCEEDED', 'STALE')"
                        + "   )"
                        + " ORDER BY c.id ASC",
                new MapSqlParameterSource("institutionId", institutionId),
                (rs, rowNum) -> rs.getObject("id", UUID.class));
    }

    @Override
    public void insertQueued(CalculationRun run, UUID actorId) {
        jdbc.update(
                "INSERT INTO calculation_runs ("
                        + " id, course_id, policy_version_id, run_type, status, is_current,"
                        + " input_hash, supersedes_run_id, triggered_by, trigger_reason,"
                        + " student_count, trace_json, updated_by)"
                        + " VALUES ("
                        + " :id, :courseId, :policyVersionId, :runType, 'QUEUED', false,"
                        + " :inputHash, :supersedesRunId, :triggeredBy, :triggerReason,"
                        + " :studentCount, CAST(:traceJson AS jsonb), :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", run.id())
                        .addValue("courseId", run.courseId())
                        .addValue("policyVersionId", run.policyVersionId())
                        .addValue("runType", run.runType().name())
                        .addValue("inputHash", run.inputHash())
                        .addValue("supersedesRunId", run.supersedesRunId())
                        .addValue("triggeredBy", run.triggeredBy())
                        .addValue("triggerReason", run.triggerReason().name())
                        .addValue("studentCount", run.studentCount())
                        .addValue("traceJson", toJson(run.traceJson()))
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void markRunning(UUID runId, Instant startedAt, UUID actorId) {
        jdbc.update(
                "UPDATE calculation_runs SET"
                        + " status = 'RUNNING',"
                        + " started_at = :startedAt,"
                        + " updated_by = :updatedBy"
                        + " WHERE id = :id AND status = 'QUEUED'",
                new MapSqlParameterSource()
                        .addValue("id", runId)
                        .addValue("startedAt", Timestamp.from(startedAt))
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void supersedeCurrentSucceeded(UUID courseId, UUID actorId) {
        jdbc.update(
                "UPDATE calculation_runs SET"
                        + " is_current = false,"
                        + " status = 'SUPERSEDED',"
                        + " updated_by = :updatedBy"
                        + " WHERE course_id = :courseId AND is_current = true AND status = 'SUCCEEDED'",
                new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void markSucceeded(
            UUID runId,
            Instant completedAt,
            Map<String, Object> traceJson,
            UUID actorId) {
        jdbc.update(
                "UPDATE calculation_runs SET"
                        + " status = 'SUCCEEDED',"
                        + " is_current = true,"
                        + " completed_at = :completedAt,"
                        + " trace_json = CAST(:traceJson AS jsonb),"
                        + " updated_by = :updatedBy"
                        + " WHERE id = :id AND status = 'RUNNING'",
                new MapSqlParameterSource()
                        .addValue("id", runId)
                        .addValue("completedAt", Timestamp.from(completedAt))
                        .addValue("traceJson", toJson(traceJson))
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void markFailed(
            UUID runId,
            String errorCode,
            String errorMessage,
            Instant completedAt,
            UUID actorId) {
        jdbc.update(
                "UPDATE calculation_runs SET"
                        + " status = 'FAILED',"
                        + " is_current = false,"
                        + " error_code = :errorCode,"
                        + " error_message = :errorMessage,"
                        + " completed_at = :completedAt,"
                        + " updated_by = :updatedBy"
                        + " WHERE id = :id AND status IN ('QUEUED', 'RUNNING')",
                new MapSqlParameterSource()
                        .addValue("id", runId)
                        .addValue("errorCode", errorCode)
                        .addValue("errorMessage", errorMessage)
                        .addValue("completedAt", Timestamp.from(completedAt))
                        .addValue("updatedBy", actorId));
    }

    @Override
    public int markCourseRunsStale(UUID courseId, UUID actorId) {
        return jdbc.update(
                "UPDATE calculation_runs SET"
                        + " is_current = false,"
                        + " status = 'STALE',"
                        + " updated_by = :updatedBy"
                        + " WHERE course_id = :courseId AND is_current = true AND status = 'SUCCEEDED'",
                new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("updatedBy", actorId));
    }

    private CalculationRun mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp startedAt = rs.getTimestamp("started_at");
        Timestamp completedAt = rs.getTimestamp("completed_at");
        Integer studentCount = rs.getObject("student_count", Integer.class);
        return new CalculationRun(
                rs.getObject("id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("policy_version_id", UUID.class),
                CalculationRunType.valueOf(rs.getString("run_type")),
                CalculationRunStatus.valueOf(rs.getString("status")),
                rs.getBoolean("is_current"),
                rs.getString("input_hash"),
                rs.getObject("supersedes_run_id", UUID.class),
                rs.getObject("triggered_by", UUID.class),
                CalculationTriggerReason.valueOf(rs.getString("trigger_reason")),
                studentCount,
                rs.getString("error_code"),
                rs.getString("error_message"),
                startedAt == null ? null : startedAt.toInstant(),
                completedAt == null ? null : completedAt.toInstant(),
                fromJson(rs.getString("trace_json_text")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private String toJson(Map<String, Object> value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize run trace JSON", exception);
        }
    }

    private Map<String, Object> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(json, MAP_TYPE);
            return parsed == null ? Map.of() : Collections.unmodifiableMap(parsed);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to parse run trace JSON", exception);
        }
    }
}
