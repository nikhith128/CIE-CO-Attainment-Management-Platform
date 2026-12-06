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

/**
 * Explicit JDBC implementation over {@code course_faculty}.
 *
 * <p>Optional filters are appended conditionally so {@code null} UUID parameters are never bound to
 * untyped PostgreSQL placeholders.</p>
 */
@Repository
public class JdbcCourseFacultyRepository implements CourseFacultyRepository {

    private static final String COLUMNS =
            "cf.id, cf.course_id, cf.faculty_user_id, u.full_name AS faculty_name,"
                    + " u.email AS faculty_email, cf.academic_year_id, cf.semester_id,"
                    + " cf.section_id, cf.created_at, cf.updated_at";

    private static final String FROM =
            " FROM course_faculty cf"
                    + " JOIN courses c ON c.id = cf.course_id"
                    + " JOIN departments d ON d.id = c.department_id"
                    + " JOIN users u ON u.id = cf.faculty_user_id"
                    + " WHERE d.institution_id = :institutionId"
                    + " AND cf.course_id = :courseId"
                    + " AND cf.deleted_at IS NULL AND c.deleted_at IS NULL"
                    + " AND d.deleted_at IS NULL AND u.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "cf.id",
            "facultyName", "u.full_name",
            "createdAt", "cf.created_at",
            "updatedAt", "cf.updated_at");

    private static final RowMapper<CourseFacultyAssignment> ROW_MAPPER = (rs, rowNum) ->
            new CourseFacultyAssignment(
                    rs.getObject("id", UUID.class),
                    rs.getObject("course_id", UUID.class),
                    rs.getObject("faculty_user_id", UUID.class),
                    rs.getString("faculty_name"),
                    rs.getString("faculty_email"),
                    rs.getObject("academic_year_id", UUID.class),
                    rs.getObject("semester_id", UUID.class),
                    rs.getObject("section_id", UUID.class),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCourseFacultyRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<CourseFacultyAssignment> findPage(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            Pageable pageable) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(FROM);
        appendFilter(where, parameters, "cf.academic_year_id", "academicYearId", academicYearId);
        appendFilter(where, parameters, "cf.semester_id", "semesterId", semesterId);
        appendFilter(where, parameters, "cf.section_id", "sectionId", sectionId);

        List<CourseFacultyAssignment> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<CourseFacultyAssignment> findById(UUID institutionId, UUID id) {
        List<CourseFacultyAssignment> rows = jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM course_faculty cf"
                        + " JOIN courses c ON c.id = cf.course_id"
                        + " JOIN departments d ON d.id = c.department_id"
                        + " JOIN users u ON u.id = cf.faculty_user_id"
                        + " WHERE d.institution_id = :institutionId AND cf.id = :id"
                        + " AND cf.deleted_at IS NULL AND c.deleted_at IS NULL"
                        + " AND d.deleted_at IS NULL AND u.deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public List<CourseFacultyAssignment> findActiveForUser(
            UUID institutionId,
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("facultyUserId", facultyUserId);

        StringBuilder where = new StringBuilder(FROM)
                .append(" AND cf.faculty_user_id = :facultyUserId");
        appendFilter(where, parameters, "cf.academic_year_id", "academicYearId", academicYearId);
        appendFilter(where, parameters, "cf.semester_id", "semesterId", semesterId);
        appendFilter(where, parameters, "cf.section_id", "sectionId", sectionId);

        return jdbc.query(
                "SELECT " + COLUMNS + where + " ORDER BY cf.created_at ASC, cf.id ASC",
                parameters,
                ROW_MAPPER);
    }

    @Override
    public boolean existsAssignment(
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("courseId", courseId)
                .addValue("facultyUserId", facultyUserId)
                .addValue("academicYearId", academicYearId)
                .addValue("semesterId", semesterId);

        StringBuilder sql = new StringBuilder("SELECT EXISTS (SELECT 1 FROM course_faculty"
                + " WHERE course_id = :courseId"
                + " AND faculty_user_id = :facultyUserId"
                + " AND academic_year_id = :academicYearId"
                + " AND semester_id = :semesterId"
                + " AND deleted_at IS NULL");
        if (sectionId == null) {
            sql.append(" AND section_id IS NULL)");
        } else {
            sql.append(" AND section_id = :sectionId)");
            parameters.addValue("sectionId", sectionId);
        }

        Boolean exists = jdbc.queryForObject(sql.toString(), parameters, Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(
            UUID id,
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            UUID actorId) {

        jdbc.update(
                "INSERT INTO course_faculty"
                        + " (id, course_id, faculty_user_id, academic_year_id, semester_id,"
                        + " section_id, updated_by)"
                        + " VALUES (:id, :courseId, :facultyUserId, :academicYearId,"
                        + " :semesterId, :sectionId, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("courseId", courseId)
                        .addValue("facultyUserId", facultyUserId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId)
                        .addValue("sectionId", sectionId)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void softDelete(UUID id, UUID actorId) {
        jdbc.update(
                "UPDATE course_faculty"
                        + " SET deleted_at = now(), updated_by = :updatedBy"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("id", id).addValue("updatedBy", actorId));
    }

    private static void appendFilter(
            StringBuilder where,
            MapSqlParameterSource parameters,
            String column,
            String parameterName,
            UUID value) {

        if (value != null) {
            where.append(" AND ").append(column).append(" = :").append(parameterName);
            parameters.addValue(parameterName, value);
        }
    }
}
