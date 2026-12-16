package com.cie.attainment.reporting;

import com.cie.attainment.common.persistence.SqlSort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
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

@Repository
public class JdbcReportSnapshotRepository implements ReportSnapshotRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private static final String COLUMNS =
            "id, institution_id, department_id, course_id, academic_year_id, semester_id,"
                    + " policy_version_id, calculation_run_id, report_type, version_no, status,"
                    + " report_data::text AS report_data_text,"
                    + " mappings_used::text AS mappings_used_text,"
                    + " policy_used::text AS policy_used_text,"
                    + " file_name, storage_key, file_hash, generated_by, generated_at,"
                    + " archived_at, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "versionNo", "version_no",
            "generatedAt", "generated_at",
            "status", "status",
            "reportType", "report_type");

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<ReportSnapshot> mapper = this::mapRow;

    public JdbcReportSnapshotRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public Page<ReportSnapshot> findPageByCourse(
            UUID institutionId, UUID courseId, ReportType reportType, Pageable pageable) {
        StringBuilder where = new StringBuilder(
                " FROM report_snapshots WHERE institution_id = :institutionId AND course_id = :courseId");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
        if (reportType != null) {
            where.append(" AND report_type = :reportType");
            params.addValue("reportType", reportType.name());
        }
        List<ReportSnapshot> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                params,
                mapper);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<ReportSnapshot> findById(UUID institutionId, UUID snapshotId) {
        List<ReportSnapshot> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM report_snapshots"
                        + " WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", snapshotId),
                mapper);
        return rows.stream().findFirst();
    }

    @Override
    public int nextVersion(
            UUID institutionId, ReportType reportType, UUID courseId, UUID academicYearId, UUID semesterId) {
        Integer max = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) FROM report_snapshots"
                        + " WHERE institution_id = :institutionId"
                        + "   AND report_type = :reportType"
                        + "   AND course_id IS NOT DISTINCT FROM :courseId"
                        + "   AND academic_year_id = :academicYearId"
                        + "   AND semester_id IS NOT DISTINCT FROM :semesterId",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("reportType", reportType.name())
                        .addValue("courseId", courseId, Types.OTHER)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId, Types.OTHER),
                Integer.class);
        return (max == null ? 0 : max) + 1;
    }

    @Override
    public void insert(ReportSnapshot s, UUID actorId) {
        jdbc.update(
                "INSERT INTO report_snapshots ("
                        + " id, institution_id, department_id, course_id, academic_year_id, semester_id,"
                        + " policy_version_id, calculation_run_id, report_type, version_no, status,"
                        + " report_data, mappings_used, policy_used, file_name, storage_key, file_hash,"
                        + " generated_by, generated_at, archived_at, updated_by)"
                        + " VALUES ("
                        + " :id, :institutionId, :departmentId, :courseId, :academicYearId, :semesterId,"
                        + " :policyVersionId, :calculationRunId, :reportType, :versionNo, :status,"
                        + " CAST(:reportData AS jsonb), CAST(:mappingsUsed AS jsonb), CAST(:policyUsed AS jsonb),"
                        + " :fileName, :storageKey, :fileHash, :generatedBy, :generatedAt, :archivedAt, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", s.id())
                        .addValue("institutionId", s.institutionId())
                        .addValue("departmentId", s.departmentId(), Types.OTHER)
                        .addValue("courseId", s.courseId(), Types.OTHER)
                        .addValue("academicYearId", s.academicYearId())
                        .addValue("semesterId", s.semesterId(), Types.OTHER)
                        .addValue("policyVersionId", s.policyVersionId(), Types.OTHER)
                        .addValue("calculationRunId", s.calculationRunId(), Types.OTHER)
                        .addValue("reportType", s.reportType().name())
                        .addValue("versionNo", s.versionNo())
                        .addValue("status", s.status().name())
                        .addValue("reportData", toJson(s.reportData()))
                        .addValue("mappingsUsed", toJson(s.mappingsUsed() == null ? Map.of() : s.mappingsUsed()))
                        .addValue("policyUsed", toJson(s.policyUsed()), Types.VARCHAR)
                        .addValue("fileName", s.fileName(), Types.VARCHAR)
                        .addValue("storageKey", s.storageKey(), Types.VARCHAR)
                        .addValue("fileHash", s.fileHash(), Types.VARCHAR)
                        .addValue("generatedBy", s.generatedBy(), Types.OTHER)
                        .addValue("generatedAt", Timestamp.from(s.generatedAt()))
                        .addValue("archivedAt", s.archivedAt() == null ? null : Timestamp.from(s.archivedAt()), Types.TIMESTAMP)
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    @Override
    public void updateStatus(
            UUID institutionId, UUID snapshotId, ReportSnapshotStatus status, Instant archivedAt, UUID actorId) {
        jdbc.update(
                "UPDATE report_snapshots SET status = :status, archived_at = :archivedAt, updated_by = :updatedBy"
                        + " WHERE institution_id = :institutionId AND id = :id",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("id", snapshotId)
                        .addValue("status", status.name())
                        .addValue("archivedAt", archivedAt == null ? null : Timestamp.from(archivedAt), Types.TIMESTAMP)
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    private ReportSnapshot mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp archivedAt = rs.getTimestamp("archived_at");
        return new ReportSnapshot(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getObject("policy_version_id", UUID.class),
                rs.getObject("calculation_run_id", UUID.class),
                ReportType.valueOf(rs.getString("report_type")),
                rs.getInt("version_no"),
                ReportSnapshotStatus.valueOf(rs.getString("status")),
                fromJson(rs.getString("report_data_text")),
                fromJson(rs.getString("mappings_used_text")),
                fromJson(rs.getString("policy_used_text")),
                rs.getString("file_name"),
                rs.getString("storage_key"),
                rs.getString("file_hash"),
                rs.getObject("generated_by", UUID.class),
                rs.getTimestamp("generated_at").toInstant(),
                archivedAt == null ? null : archivedAt.toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private String toJson(Map<String, Object> map) {
        if (map == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to serialize snapshot JSON", e);
        }
    }

    private Map<String, Object> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            return Map.of("raw", json);
        }
    }
}
