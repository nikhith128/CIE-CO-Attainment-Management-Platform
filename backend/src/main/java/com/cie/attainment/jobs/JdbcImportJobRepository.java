package com.cie.attainment.jobs;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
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

/** Explicit JDBC implementation over {@code import_jobs}. */
@Repository
public class JdbcImportJobRepository implements ImportJobRepository {

    private static final String COLUMNS = """
            id, institution_id, course_id, assessment_id, uploaded_by, import_type,
            file_name, file_type, file_size_bytes, file_hash, storage_key, sheet_name,
            idempotency_key, status, total_rows, successful_rows, warning_rows, failed_rows,
            error_summary::text AS error_summary, source_metadata::text AS source_metadata,
            started_at, completed_at, created_at, updated_at
            """;

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "status", "status",
            "importType", "import_type",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private static final RowMapper<ImportJob> ROW_MAPPER = JdbcImportJobRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcImportJobRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<ImportJob> findPage(
            UUID institutionId,
            ImportJobType importType,
            ImportJobStatus status,
            UUID courseId,
            Pageable pageable) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(" WHERE institution_id = :institutionId");
        if (importType != null) {
            params.addValue("importType", importType.name());
            where.append(" AND import_type = :importType");
        }
        if (status != null) {
            params.addValue("status", status.name());
            where.append(" AND status = :status");
        }
        if (courseId != null) {
            params.addValue("courseId", courseId);
            where.append(" AND course_id = :courseId");
        }

        String sql = "SELECT " + COLUMNS + " FROM import_jobs"
                + where
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<ImportJob> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*) FROM import_jobs" + where, params, Long.class),
                0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<ImportJob> findById(UUID institutionId, UUID jobId) {
        List<ImportJob> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM import_jobs"
                        + " WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", jobId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<ImportJob> findByIdempotencyKey(UUID institutionId, String idempotencyKey) {
        List<ImportJob> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM import_jobs"
                        + " WHERE institution_id = :institutionId AND idempotency_key = :key",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("key", idempotencyKey),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public void insert(ImportJob job, UUID actorId) {
        jdbc.update(
                """
                INSERT INTO import_jobs (
                    id, institution_id, course_id, assessment_id, uploaded_by, import_type,
                    file_name, file_type, file_size_bytes, file_hash, storage_key, sheet_name,
                    idempotency_key, status, total_rows, successful_rows, warning_rows, failed_rows,
                    error_summary, source_metadata, started_at, completed_at, updated_by)
                VALUES (
                    :id, :institutionId, :courseId, :assessmentId, :uploadedBy, :importType,
                    :fileName, :fileType, :fileSizeBytes, :fileHash, :storageKey, :sheetName,
                    :idempotencyKey, :status, :totalRows, :successfulRows, :warningRows, :failedRows,
                    CAST(:errorSummary AS jsonb), CAST(:sourceMetadata AS jsonb),
                    :startedAt, :completedAt, :updatedBy)
                """,
                new MapSqlParameterSource()
                        .addValue("id", job.id())
                        .addValue("institutionId", job.institutionId())
                        .addValue("courseId", job.courseId())
                        .addValue("assessmentId", job.assessmentId())
                        .addValue("uploadedBy", job.uploadedBy())
                        .addValue("importType", job.importType().name())
                        .addValue("fileName", job.fileName())
                        .addValue("fileType", job.fileType())
                        .addValue("fileSizeBytes", job.fileSizeBytes())
                        .addValue("fileHash", job.fileHash())
                        .addValue("storageKey", job.storageKey())
                        .addValue("sheetName", job.sheetName())
                        .addValue("idempotencyKey", job.idempotencyKey())
                        .addValue("status", job.status().name())
                        .addValue("totalRows", job.totalRows())
                        .addValue("successfulRows", job.successfulRows())
                        .addValue("warningRows", job.warningRows())
                        .addValue("failedRows", job.failedRows())
                        .addValue("errorSummary", job.errorSummaryJson())
                        .addValue("sourceMetadata", job.sourceMetadataJson())
                        .addValue("startedAt", ts(job.startedAt()))
                        .addValue("completedAt", ts(job.completedAt()))
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void updateStatus(
            UUID institutionId,
            UUID jobId,
            ImportJobStatus status,
            int successfulRows,
            int warningRows,
            int failedRows,
            String errorSummaryJson,
            Instant startedAt,
            Instant completedAt,
            UUID actorId) {
        jdbc.update(
                """
                UPDATE import_jobs
                   SET status = :status,
                       successful_rows = :successfulRows,
                       warning_rows = :warningRows,
                       failed_rows = :failedRows,
                       error_summary = CAST(:errorSummary AS jsonb),
                       started_at = :startedAt,
                       completed_at = :completedAt,
                       updated_by = :updatedBy
                 WHERE institution_id = :institutionId
                   AND id = :id
                """,
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("id", jobId)
                        .addValue("status", status.name())
                        .addValue("successfulRows", successfulRows)
                        .addValue("warningRows", warningRows)
                        .addValue("failedRows", failedRows)
                        .addValue("errorSummary", errorSummaryJson)
                        .addValue("startedAt", ts(startedAt))
                        .addValue("completedAt", ts(completedAt))
                        .addValue("updatedBy", actorId));
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static ImportJob mapRow(ResultSet rs, int rowNum) throws SQLException {
        Long fileSize = rs.getObject("file_size_bytes") == null
                ? null
                : rs.getLong("file_size_bytes");
        return new ImportJob(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("assessment_id", UUID.class),
                rs.getObject("uploaded_by", UUID.class),
                ImportJobType.valueOf(rs.getString("import_type")),
                rs.getString("file_name"),
                rs.getString("file_type"),
                fileSize,
                rs.getString("file_hash"),
                rs.getString("storage_key"),
                rs.getString("sheet_name"),
                rs.getString("idempotency_key"),
                ImportJobStatus.valueOf(rs.getString("status")),
                rs.getInt("total_rows"),
                rs.getInt("successful_rows"),
                rs.getInt("warning_rows"),
                rs.getInt("failed_rows"),
                rs.getString("error_summary"),
                rs.getString("source_metadata"),
                instant(rs, "started_at"),
                instant(rs, "completed_at"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
