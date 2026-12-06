package com.cie.attainment.course;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.ResultSet;
import java.sql.SQLException;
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
 * Explicit JDBC implementation over {@code courses}.
 *
 * <p>The join to {@code departments} scopes every row to the caller's institution. The optional
 * department filter is appended only when supplied.</p>
 */
@Repository
public class JdbcCourseRepository implements CourseRepository {

    private static final String COLUMNS =
            "c.id, c.department_id, c.course_code, c.course_name, c.credits, c.course_type,"
                    + " c.expected_co_count, c.created_at, c.updated_at";

    private static final String FROM =
            " FROM courses c JOIN departments d ON d.id = c.department_id"
                    + " WHERE d.institution_id = :institutionId"
                    + " AND c.deleted_at IS NULL AND d.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "c.id",
            "code", "c.course_code",
            "title", "c.course_name",
            "credits", "c.credits",
            "createdAt", "c.created_at",
            "updatedAt", "c.updated_at");

    private static final RowMapper<Course> ROW_MAPPER = (rs, rowNum) -> new Course(
            rs.getObject("id", UUID.class),
            rs.getObject("department_id", UUID.class),
            rs.getString("course_code"),
            rs.getString("course_name"),
            rs.getBigDecimal("credits"),
            rs.getString("course_type"),
            nullableInt(rs, "expected_co_count"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCourseRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Course> findPage(UUID institutionId, UUID departmentId, Pageable pageable) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String where = FROM;
        if (departmentId != null) {
            where = where + " AND c.department_id = :departmentId";
            parameters.addValue("departmentId", departmentId);
        }

        List<Course> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<Course> findById(UUID institutionId, UUID id) {
        List<Course> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND c.id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByCode(UUID departmentId, String code) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM courses"
                        + " WHERE department_id = :departmentId AND course_code = :code"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("departmentId", departmentId).addValue("code", code),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(Course course, UUID actorId) {
        jdbc.update(
                "INSERT INTO courses"
                        + " (id, department_id, course_code, course_name, credits, course_type,"
                        + " expected_co_count, updated_by)"
                        + " VALUES (:id, :departmentId, :code, :title, :credits, :courseType,"
                        + " :expectedCoCount, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", course.id())
                        .addValue("departmentId", course.departmentId())
                        .addValue("code", course.code())
                        .addValue("title", course.title())
                        .addValue("credits", course.credits())
                        .addValue("courseType", course.courseType())
                        .addValue("expectedCoCount", course.expectedCoCount())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void update(Course course, UUID actorId) {
        jdbc.update(
                "UPDATE courses"
                        + " SET course_name = :title,"
                        + "     credits = :credits,"
                        + "     course_type = :courseType,"
                        + "     expected_co_count = :expectedCoCount,"
                        + "     updated_by = :updatedBy"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", course.id())
                        .addValue("title", course.title())
                        .addValue("credits", course.credits())
                        .addValue("courseType", course.courseType())
                        .addValue("expectedCoCount", course.expectedCoCount())
                        .addValue("updatedBy", actorId));
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}
