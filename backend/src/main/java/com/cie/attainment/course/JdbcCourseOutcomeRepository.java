package com.cie.attainment.course;

import com.cie.attainment.common.persistence.SqlSort;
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

/** Explicit JDBC implementation over {@code course_outcomes}. */
@Repository
public class JdbcCourseOutcomeRepository implements CourseOutcomeRepository {

    private static final String COLUMNS =
            "co.id, co.course_id, co.co_number, co.co_code, co.statement, co.target_value,"
                    + " co.created_at, co.updated_at";

    private static final String FROM =
            " FROM course_outcomes co"
                    + " JOIN courses c ON c.id = co.course_id"
                    + " JOIN departments d ON d.id = c.department_id"
                    + " WHERE d.institution_id = :institutionId"
                    + " AND co.deleted_at IS NULL AND c.deleted_at IS NULL AND d.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "co.id",
            "coNumber", "co.co_number",
            "coCode", "co.co_code",
            "createdAt", "co.created_at",
            "updatedAt", "co.updated_at");

    private static final RowMapper<CourseOutcome> ROW_MAPPER = (rs, rowNum) -> new CourseOutcome(
            rs.getObject("id", UUID.class),
            rs.getObject("course_id", UUID.class),
            rs.getInt("co_number"),
            rs.getString("co_code"),
            rs.getString("statement"),
            rs.getBigDecimal("target_value"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCourseOutcomeRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<CourseOutcome> findPage(UUID institutionId, UUID courseId, Pageable pageable) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String where = FROM + " AND co.course_id = :courseId";
        List<CourseOutcome> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public List<CourseOutcome> findAllByCourse(UUID institutionId, UUID courseId) {
        return jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND co.course_id = :courseId"
                        + " ORDER BY co.co_number ASC, co.id ASC",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("courseId", courseId),
                ROW_MAPPER);
    }

    @Override
    public Optional<CourseOutcome> findById(UUID institutionId, UUID id) {
        List<CourseOutcome> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND co.id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public int maxCoNumber(UUID courseId) {
        Integer max = jdbc.queryForObject(
                "SELECT coalesce(max(co_number), 0) FROM course_outcomes"
                        + " WHERE course_id = :courseId AND deleted_at IS NULL",
                new MapSqlParameterSource("courseId", courseId),
                Integer.class);
        return max == null ? 0 : max;
    }

    @Override
    public boolean existsByCode(UUID courseId, String coCode) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM course_outcomes"
                        + " WHERE course_id = :courseId AND co_code = :coCode"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("courseId", courseId).addValue("coCode", coCode),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean existsByNumber(UUID courseId, int coNumber) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM course_outcomes"
                        + " WHERE course_id = :courseId AND co_number = :coNumber"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("courseId", courseId).addValue("coNumber", coNumber),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(CourseOutcome outcome, UUID actorId) {
        jdbc.update(
                "INSERT INTO course_outcomes"
                        + " (id, course_id, co_number, co_code, statement, target_value,"
                        + " updated_by)"
                        + " VALUES (:id, :courseId, :coNumber, :coCode, :statement, :targetValue,"
                        + " :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", outcome.id())
                        .addValue("courseId", outcome.courseId())
                        .addValue("coNumber", outcome.coNumber())
                        .addValue("coCode", outcome.coCode())
                        .addValue("statement", outcome.statement())
                        .addValue("targetValue", outcome.targetValue())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void updateOrderAndCode(UUID id, int coNumber, String coCode, UUID actorId) {
        jdbc.update(
                "UPDATE course_outcomes"
                        + " SET co_number = :coNumber, co_code = :coCode, updated_by = :updatedBy"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("coNumber", coNumber)
                        .addValue("coCode", coCode)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void updateCodeOnly(UUID id, String coCode, UUID actorId) {
        jdbc.update(
                "UPDATE course_outcomes"
                        + " SET co_code = :coCode, updated_by = :updatedBy"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("coCode", coCode)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void updateNumberOnly(UUID id, int coNumber, UUID actorId) {
        jdbc.update(
                "UPDATE course_outcomes"
                        + " SET co_number = :coNumber, updated_by = :updatedBy"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("coNumber", coNumber)
                        .addValue("updatedBy", actorId));
    }
}
