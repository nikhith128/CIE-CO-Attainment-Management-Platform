package com.cie.attainment.student;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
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

/** Explicit JDBC implementation over {@code students}. */
@Repository
public class JdbcStudentRepository implements StudentRepository {

    private static final String COLUMNS = """
            id, institution_id, department_id, user_id, usn, full_name, email,
            admission_year, current_semester_id, status, created_at, updated_at
            """;

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "usn", "usn",
            "fullName", "full_name",
            "status", "status",
            "admissionYear", "admission_year",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private static final RowMapper<Student> ROW_MAPPER = JdbcStudentRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcStudentRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Student> findPage(
            UUID institutionId,
            String search,
            UUID departmentId,
            StudentStatus status,
            Pageable pageable) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(
                " WHERE institution_id = :institutionId AND deleted_at IS NULL");

        if (search != null && !search.isBlank()) {
            params.addValue("search", "%" + search.strip().toLowerCase() + "%");
            where.append(" AND (lower(usn) LIKE :search OR lower(full_name) LIKE :search)");
        }
        if (departmentId != null) {
            params.addValue("departmentId", departmentId);
            where.append(" AND department_id = :departmentId");
        }
        if (status != null) {
            params.addValue("status", status.name());
            where.append(" AND status = :status");
        }

        String sql = "SELECT " + COLUMNS + " FROM students"
                + where
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<Student> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*) FROM students" + where, params, Long.class),
                0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<Student> findById(UUID institutionId, UUID id) {
        List<Student> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM students"
                        + " WHERE institution_id = :institutionId AND id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<Student> findByUserId(UUID institutionId, UUID userId) {
        List<Student> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM students"
                        + " WHERE institution_id = :institutionId AND user_id = :userId AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("userId", userId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<Student> findByUsn(UUID institutionId, String normalizedUsn) {
        List<Student> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM students"
                        + " WHERE institution_id = :institutionId AND usn = :usn AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("usn", normalizedUsn),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public List<Student> findByUsns(UUID institutionId, Collection<String> normalizedUsns) {
        if (normalizedUsns == null || normalizedUsns.isEmpty()) {
            return List.of();
        }
        return jdbc.query(
                "SELECT " + COLUMNS + " FROM students"
                        + " WHERE institution_id = :institutionId AND usn IN (:usns)"
                        + " AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("usns", normalizedUsns),
                ROW_MAPPER);
    }

    @Override
    public boolean existsByUsn(UUID institutionId, String normalizedUsn) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM students"
                        + " WHERE institution_id = :institutionId AND usn = :usn"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("usn", normalizedUsn),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(Student student, UUID actorId) {
        jdbc.update(
                """
                INSERT INTO students (
                    id, institution_id, department_id, user_id, usn, full_name, email,
                    admission_year, current_semester_id, status, updated_by)
                VALUES (
                    :id, :institutionId, :departmentId, :userId, :usn, :fullName, :email,
                    :admissionYear, :currentSemesterId, :status, :updatedBy)
                """,
                new MapSqlParameterSource()
                        .addValue("id", student.id())
                        .addValue("institutionId", student.institutionId())
                        .addValue("departmentId", student.departmentId())
                        .addValue("userId", student.userId())
                        .addValue("usn", student.usn())
                        .addValue("fullName", student.fullName())
                        .addValue("email", student.email())
                        .addValue("admissionYear", student.admissionYear())
                        .addValue("currentSemesterId", student.currentSemesterId())
                        .addValue("status", student.status().name())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void update(Student student, UUID actorId) {
        jdbc.update(
                """
                UPDATE students
                   SET department_id = :departmentId,
                       full_name = :fullName,
                       email = :email,
                       admission_year = :admissionYear,
                       current_semester_id = :currentSemesterId,
                       status = :status,
                       updated_by = :updatedBy
                 WHERE institution_id = :institutionId
                   AND id = :id
                   AND deleted_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("institutionId", student.institutionId())
                        .addValue("id", student.id())
                        .addValue("departmentId", student.departmentId())
                        .addValue("fullName", student.fullName())
                        .addValue("email", student.email())
                        .addValue("admissionYear", student.admissionYear())
                        .addValue("currentSemesterId", student.currentSemesterId())
                        .addValue("status", student.status().name())
                        .addValue("updatedBy", actorId));
    }

    private static Student mapRow(ResultSet rs, int rowNum) throws SQLException {
        Integer admissionYear = rs.getObject("admission_year") == null
                ? null
                : rs.getInt("admission_year");
        return new Student(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("usn"),
                rs.getString("full_name"),
                rs.getString("email"),
                admissionYear,
                rs.getObject("current_semester_id", UUID.class),
                StudentStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
