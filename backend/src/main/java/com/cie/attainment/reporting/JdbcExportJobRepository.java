package com.cie.attainment.reporting;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcExportJobRepository implements ExportJobRepository {

    private static final String COLUMNS =
            "id, institution_id, course_id, report_snapshot_id, requested_by, report_type,"
                    + " scope_type, format, status, progress, idempotency_key, file_name,"
                    + " storage_key, file_hash, expires_at, error_code, error_message,"
                    + " started_at, completed_at, created_at, updated_at";

    private static final RowMapper<ExportJob> ROW_MAPPER = JdbcExportJobRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcExportJobRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ExportJob> findById(UUID institutionId, UUID jobId) {
        List<ExportJob> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM export_jobs WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", jobId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<ExportJob> findByIdempotencyKey(UUID institutionId, String idempotencyKey) {
        List<ExportJob> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM export_jobs"
                        + " WHERE institution_id = :institutionId AND idempotency_key = :key",
                new MapSqlParameterSource("institutionId", institutionId).addValue("key", idempotencyKey),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public void insert(ExportJob job, UUID actorId) {
        jdbc.update(
                "INSERT INTO export_jobs ("
                        + " id, institution_id, course_id, report_snapshot_id, requested_by, report_type,"
                        + " scope_type, format, status, progress, idempotency_key, updated_by)"
                        + " VALUES ("
                        + " :id, :institutionId, :courseId, :snapshotId, :requestedBy, :reportType,"
                        + " :scopeType, :format, :status, :progress, :idempotencyKey, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", job.id())
                        .addValue("institutionId", job.institutionId())
                        .addValue("courseId", job.courseId(), Types.OTHER)
                        .addValue("snapshotId", job.reportSnapshotId(), Types.OTHER)
                        .addValue("requestedBy", job.requestedBy(), Types.OTHER)
                        .addValue("reportType", job.reportType().name())
                        .addValue("scopeType", job.scopeType())
                        .addValue("format", job.format().name())
                        .addValue("status", job.status().name())
                        .addValue("progress", job.progress())
                        .addValue("idempotencyKey", job.idempotencyKey(), Types.VARCHAR)
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    @Override
    public void markRunning(UUID institutionId, UUID jobId, Instant startedAt, int progress, UUID actorId) {
        jdbc.update(
                "UPDATE export_jobs SET status = 'RUNNING', started_at = COALESCE(started_at, :startedAt),"
                        + " progress = :progress, updated_by = :updatedBy"
                        + " WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("id", jobId)
                        .addValue("startedAt", Timestamp.from(startedAt))
                        .addValue("progress", progress)
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    @Override
    public void markSucceeded(
            UUID institutionId,
            UUID jobId,
            String fileName,
            String storageKey,
            String fileHash,
            Instant expiresAt,
            Instant completedAt,
            UUID actorId) {
        jdbc.update(
                "UPDATE export_jobs SET status = 'SUCCEEDED', progress = 100,"
                        + " file_name = :fileName, storage_key = :storageKey, file_hash = :fileHash,"
                        + " expires_at = :expiresAt, completed_at = :completedAt, updated_by = :updatedBy"
                        + " WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("id", jobId)
                        .addValue("fileName", fileName)
                        .addValue("storageKey", storageKey)
                        .addValue("fileHash", fileHash)
                        .addValue("expiresAt", Timestamp.from(expiresAt))
                        .addValue("completedAt", Timestamp.from(completedAt))
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    @Override
    public void markFailed(
            UUID institutionId,
            UUID jobId,
            String errorCode,
            String errorMessage,
            Instant completedAt,
            UUID actorId) {
        jdbc.update(
                "UPDATE export_jobs SET status = 'FAILED', error_code = :errorCode,"
                        + " error_message = :errorMessage, completed_at = :completedAt, updated_by = :updatedBy"
                        + " WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("id", jobId)
                        .addValue("errorCode", errorCode)
                        .addValue("errorMessage", errorMessage)
                        .addValue("completedAt", Timestamp.from(completedAt))
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    private static ExportJob mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp expiresAt = rs.getTimestamp("expires_at");
        Timestamp startedAt = rs.getTimestamp("started_at");
        Timestamp completedAt = rs.getTimestamp("completed_at");
        return new ExportJob(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("report_snapshot_id", UUID.class),
                rs.getObject("requested_by", UUID.class),
                ReportType.valueOf(rs.getString("report_type")),
                rs.getString("scope_type"),
                ExportFormat.valueOf(rs.getString("format")),
                ExportJobStatus.valueOf(rs.getString("status")),
                rs.getInt("progress"),
                rs.getString("idempotency_key"),
                rs.getString("file_name"),
                rs.getString("storage_key"),
                rs.getString("file_hash"),
                expiresAt == null ? null : expiresAt.toInstant(),
                rs.getString("error_code"),
                rs.getString("error_message"),
                startedAt == null ? null : startedAt.toInstant(),
                completedAt == null ? null : completedAt.toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
