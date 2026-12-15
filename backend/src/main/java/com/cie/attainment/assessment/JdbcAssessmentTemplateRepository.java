package com.cie.attainment.assessment;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.Date;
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

/** Explicit JDBC implementation over {@code assessment_config}. */
@Repository
public class JdbcAssessmentTemplateRepository implements AssessmentTemplateRepository {

    private static final String COLUMNS =
            "ac.id, ac.institution_id, ac.course_id, ac.config_name, ac.assessment_type,"
                    + " ac.assessment_category, ac.version_no, ac.max_marks, ac.weightage,"
                    + " ac.structure::text AS structure_json, ac.effective_from, ac.superseded_at,"
                    + " ac.created_at, ac.updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "ac.id",
            "configName", "ac.config_name",
            "assessmentType", "ac.assessment_type",
            "versionNo", "ac.version_no",
            "createdAt", "ac.created_at",
            "updatedAt", "ac.updated_at");

    private static final RowMapper<AssessmentTemplate> ROW_MAPPER = (rs, rowNum) ->
            new AssessmentTemplate(
                    rs.getObject("id", UUID.class),
                    rs.getObject("institution_id", UUID.class),
                    rs.getObject("course_id", UUID.class),
                    rs.getString("config_name"),
                    rs.getString("assessment_type"),
                    AssessmentCategory.valueOf(rs.getString("assessment_category")),
                    rs.getInt("version_no"),
                    rs.getBigDecimal("max_marks"),
                    rs.getBigDecimal("weightage"),
                    rs.getString("structure_json"),
                    rs.getDate("effective_from").toLocalDate(),
                    rs.getTimestamp("superseded_at") == null
                            ? null
                            : rs.getTimestamp("superseded_at").toInstant(),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAssessmentTemplateRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<AssessmentTemplate> findVisible(
            UUID institutionId, UUID courseId, String assessmentType, Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId, Types.OTHER)
                .addValue("assessmentType", assessmentType, Types.VARCHAR)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(
                " FROM assessment_config ac"
                        + " WHERE ac.deleted_at IS NULL AND ac.superseded_at IS NULL"
                        + "   AND (ac.institution_id IS NULL OR ac.institution_id = :institutionId)");
        if (courseId == null) {
            where.append(" AND ac.course_id IS NULL");
        } else {
            where.append(" AND (ac.course_id IS NULL OR ac.course_id = :courseId)");
        }
        if (assessmentType != null && !assessmentType.isBlank()) {
            where.append(" AND upper(ac.assessment_type) = upper(:assessmentType)");
        }

        List<AssessmentTemplate> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                params,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<AssessmentTemplate> findVisibleById(UUID institutionId, UUID id) {
        List<AssessmentTemplate> rows = jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM assessment_config ac"
                        + " WHERE ac.id = :id"
                        + "   AND ac.deleted_at IS NULL"
                        + "   AND (ac.institution_id IS NULL OR ac.institution_id = :institutionId)",
                new MapSqlParameterSource("id", id).addValue("institutionId", institutionId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<AssessmentTemplate> findActiveByName(
            UUID institutionId, UUID courseId, String configName) {
        List<AssessmentTemplate> rows = jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM assessment_config ac"
                        + " WHERE ac.institution_id IS NOT DISTINCT FROM :institutionId"
                        + "   AND ac.course_id IS NOT DISTINCT FROM :courseId"
                        + "   AND lower(ac.config_name) = lower(:configName)"
                        + "   AND ac.deleted_at IS NULL AND ac.superseded_at IS NULL"
                        + " ORDER BY ac.version_no DESC LIMIT 1",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId, Types.OTHER)
                        .addValue("courseId", courseId, Types.OTHER)
                        .addValue("configName", configName),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public int nextVersionNo(UUID institutionId, UUID courseId, String configName) {
        Integer max = jdbc.queryForObject(
                "SELECT coalesce(max(version_no), 0) FROM assessment_config"
                        + " WHERE institution_id IS NOT DISTINCT FROM :institutionId"
                        + "   AND course_id IS NOT DISTINCT FROM :courseId"
                        + "   AND config_name = :configName"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId, Types.OTHER)
                        .addValue("courseId", courseId, Types.OTHER)
                        .addValue("configName", configName),
                Integer.class);
        return (max == null ? 0 : max) + 1;
    }

    @Override
    public void closePreviousVersion(UUID id, Instant supersededAt, UUID actorId) {
        jdbc.update(
                "UPDATE assessment_config"
                        + " SET superseded_at = :supersededAt, updated_by = :actorId"
                        + " WHERE id = :id AND superseded_at IS NULL AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("supersededAt", Timestamp.from(supersededAt))
                        .addValue("actorId", actorId));
    }

    @Override
    public void insert(AssessmentTemplate template, UUID actorId) {
        jdbc.update(
                "INSERT INTO assessment_config (id, institution_id, course_id, config_name,"
                        + " assessment_type, assessment_category, version_no, max_marks, weightage,"
                        + " structure, effective_from, updated_by)"
                        + " VALUES (:id, :institutionId, :courseId, :configName, :assessmentType,"
                        + " :assessmentCategory, :versionNo, :maxMarks, :weightage,"
                        + " CAST(:structure AS jsonb), :effectiveFrom, :actorId)",
                new MapSqlParameterSource()
                        .addValue("id", template.id())
                        .addValue("institutionId", template.institutionId(), Types.OTHER)
                        .addValue("courseId", template.courseId(), Types.OTHER)
                        .addValue("configName", template.configName())
                        .addValue("assessmentType", template.assessmentType())
                        .addValue("assessmentCategory", template.assessmentCategory().name())
                        .addValue("versionNo", template.versionNo())
                        .addValue("maxMarks", template.maxMarks())
                        .addValue("weightage", template.weightage(), Types.NUMERIC)
                        .addValue("structure", template.structureJson())
                        .addValue("effectiveFrom", Date.valueOf(template.effectiveFrom()))
                        .addValue("actorId", actorId));
    }
}
