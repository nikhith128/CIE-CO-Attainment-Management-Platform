package com.cie.attainment.configuration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC repository for {@code course_assessment_schemes}. */
@Repository
public class JdbcCourseAssessmentSchemeRepository implements CourseAssessmentSchemeRepository {

    private static final TypeReference<List<Map<String, Object>>> COMPONENTS_TYPE = new TypeReference<>() {
    };

    private static final String COLUMNS =
            "id, institution_id, course_id, course_type, scheme_name, max_total_marks, min_total_marks,"
                    + " components::text AS components_json, is_active, created_at, updated_at";

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<CourseAssessmentScheme> rowMapper;

    public JdbcCourseAssessmentSchemeRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.rowMapper = (rs, rowNum) -> new CourseAssessmentScheme(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getString("course_type"),
                rs.getString("scheme_name"),
                rs.getBigDecimal("max_total_marks"),
                rs.getBigDecimal("min_total_marks"),
                readComponents(rs.getString("components_json")),
                rs.getBoolean("is_active"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    @Override
    public List<CourseAssessmentScheme> findVisible(UUID institutionId, UUID courseId, String courseType) {
        StringBuilder sql = new StringBuilder("SELECT ").append(COLUMNS)
                .append(" FROM course_assessment_schemes WHERE deleted_at IS NULL")
                .append(" AND (institution_id IS NULL OR institution_id = :institutionId)");
        MapSqlParameterSource params = new MapSqlParameterSource("institutionId", institutionId);
        if (courseId != null) {
            sql.append(" AND (course_id IS NULL OR course_id = :courseId)");
            params.addValue("courseId", courseId, Types.OTHER);
        }
        if (courseType != null && !courseType.isBlank()) {
            sql.append(" AND UPPER(course_type) = UPPER(:courseType)");
            params.addValue("courseType", courseType.trim());
        }
        sql.append(" ORDER BY (course_id IS NOT NULL) DESC, (institution_id IS NOT NULL) DESC, course_type, scheme_name");
        return jdbc.query(sql.toString(), params, rowMapper);
    }

    @Override
    public Optional<CourseAssessmentScheme> findById(UUID id) {
        return jdbc.query(
                        "SELECT " + COLUMNS + " FROM course_assessment_schemes WHERE id = :id AND deleted_at IS NULL",
                        new MapSqlParameterSource("id", id),
                        rowMapper)
                .stream()
                .findFirst();
    }

    @Override
    public Optional<CourseAssessmentScheme> resolveForCourse(UUID institutionId, UUID courseId, String courseType) {
        if (courseType == null || courseType.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT " + COLUMNS + " FROM course_assessment_schemes"
                + " WHERE deleted_at IS NULL AND is_active = true"
                + " AND UPPER(course_type) = UPPER(:courseType)"
                + " AND ((course_id = :courseId AND institution_id = :institutionId)"
                + "   OR (course_id IS NULL AND institution_id = :institutionId)"
                + "   OR (course_id IS NULL AND institution_id IS NULL))"
                + " ORDER BY (course_id IS NOT NULL) DESC, (institution_id IS NOT NULL) DESC"
                + " LIMIT 1";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("courseType", courseType.trim())
                .addValue("courseId", courseId, Types.OTHER)
                .addValue("institutionId", institutionId, Types.OTHER);
        return jdbc.query(sql, params, rowMapper).stream().findFirst();
    }

    @Override
    public boolean existsActiveConflict(UUID institutionId, UUID courseId, String courseType, UUID excludeId) {
        String sql = "SELECT COUNT(*) FROM course_assessment_schemes"
                + " WHERE deleted_at IS NULL AND is_active = true"
                + " AND institution_id IS NOT DISTINCT FROM :institutionId"
                + " AND course_id IS NOT DISTINCT FROM :courseId"
                + " AND UPPER(course_type) = UPPER(:courseType)"
                + " AND (:excludeId IS NULL OR id <> :excludeId)";
        Integer count = jdbc.queryForObject(
                sql,
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId, Types.OTHER)
                        .addValue("courseId", courseId, Types.OTHER)
                        .addValue("courseType", courseType.trim())
                        .addValue("excludeId", excludeId, Types.OTHER),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public void insert(CourseAssessmentScheme scheme, UUID actorId) {
        String sql = "INSERT INTO course_assessment_schemes"
                + " (id, institution_id, course_id, course_type, scheme_name, max_total_marks,"
                + "  min_total_marks, components, is_active, created_at, updated_at, updated_by)"
                + " VALUES (:id, :institutionId, :courseId, :courseType, :schemeName, :maxTotalMarks,"
                + "  :minTotalMarks, CAST(:componentsJson AS jsonb), :active, :createdAt, :updatedAt, :actorId)";
        jdbc.update(sql, paramsFor(scheme, actorId));
    }

    @Override
    public void update(CourseAssessmentScheme scheme, UUID actorId) {
        String sql = "UPDATE course_assessment_schemes"
                + " SET course_type = :courseType, scheme_name = :schemeName,"
                + "     max_total_marks = :maxTotalMarks, min_total_marks = :minTotalMarks,"
                + "     components = CAST(:componentsJson AS jsonb), is_active = :active,"
                + "     updated_at = :updatedAt, updated_by = :actorId"
                + " WHERE id = :id AND deleted_at IS NULL";
        jdbc.update(sql, paramsFor(scheme, actorId));
    }

    private MapSqlParameterSource paramsFor(CourseAssessmentScheme scheme, UUID actorId) {
        return new MapSqlParameterSource()
                .addValue("id", scheme.id(), Types.OTHER)
                .addValue("institutionId", scheme.institutionId(), Types.OTHER)
                .addValue("courseId", scheme.courseId(), Types.OTHER)
                .addValue("courseType", scheme.courseType())
                .addValue("schemeName", scheme.schemeName())
                .addValue("maxTotalMarks", scheme.maxTotalMarks())
                .addValue("minTotalMarks", scheme.minTotalMarks())
                .addValue("componentsJson", writeComponents(scheme.components()))
                .addValue("active", scheme.active())
                .addValue("createdAt", Timestamp.from(scheme.createdAt()))
                .addValue("updatedAt", Timestamp.from(scheme.updatedAt()))
                .addValue("actorId", actorId, Types.OTHER);
    }

    private List<Map<String, Object>> readComponents(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, COMPONENTS_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize course assessment scheme components", ex);
        }
    }

    private String writeComponents(List<Map<String, Object>> components) {
        try {
            return objectMapper.writeValueAsString(components);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize course assessment scheme components", ex);
        }
    }
}
