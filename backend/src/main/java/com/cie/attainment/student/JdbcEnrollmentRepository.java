package com.cie.attainment.student;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation over {@code enrollments} joined with {@code students}. */
@Repository
public class JdbcEnrollmentRepository implements EnrollmentRepository {

    private static final String COLUMNS = """
            e.id, e.student_id, s.usn, s.full_name, s.status AS student_status, s.department_id,
            e.course_id, e.academic_year_id, e.semester_id, e.section_id, e.enrollment_date,
            e.status, e.created_at, e.updated_at
            """;

    private static final String FROM = """
             FROM enrollments e
             JOIN students s ON s.id = e.student_id
             JOIN courses c ON c.id = e.course_id
             JOIN departments d ON d.id = c.department_id
            WHERE d.institution_id = :institutionId
              AND e.course_id = :courseId
              AND e.deleted_at IS NULL
              AND s.deleted_at IS NULL
              AND c.deleted_at IS NULL
              AND d.deleted_at IS NULL
            """;

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "e.id",
            "usn", "s.usn",
            "fullName", "s.full_name",
            "status", "e.status",
            "createdAt", "e.created_at",
            "updatedAt", "e.updated_at");

    private static final RowMapper<CourseEnrollment> ROW_MAPPER = JdbcEnrollmentRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcEnrollmentRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<CourseEnrollment> findCourseRoster(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            EnrollmentStatus status,
            Pageable pageable) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(FROM);
        if (academicYearId != null) {
            params.addValue("academicYearId", academicYearId);
            where.append(" AND e.academic_year_id = :academicYearId");
        }
        if (semesterId != null) {
            params.addValue("semesterId", semesterId);
            where.append(" AND e.semester_id = :semesterId");
        }
        if (sectionId != null) {
            params.addValue("sectionId", sectionId);
            where.append(" AND e.section_id = :sectionId");
        }
        if (status != null) {
            params.addValue("status", status.name());
            where.append(" AND e.status = :status");
        }

        String sql = "SELECT " + COLUMNS + where
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<CourseEnrollment> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<CourseEnrollment> findById(UUID institutionId, UUID courseId, UUID enrollmentId) {
        List<CourseEnrollment> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND e.id = :enrollmentId",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("courseId", courseId)
                        .addValue("enrollmentId", enrollmentId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsEnrollment(
            UUID studentId, UUID courseId, UUID academicYearId, UUID semesterId) {
        Boolean exists = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1 FROM enrollments
                     WHERE student_id = :studentId
                       AND course_id = :courseId
                       AND academic_year_id = :academicYearId
                       AND semester_id = :semesterId
                       AND deleted_at IS NULL)
                """,
                new MapSqlParameterSource()
                        .addValue("studentId", studentId)
                        .addValue("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public Set<UUID> findEnrolledStudentIds(UUID courseId, UUID academicYearId, UUID semesterId) {
        List<UUID> ids = jdbc.query(
                """
                SELECT student_id FROM enrollments
                 WHERE course_id = :courseId
                   AND academic_year_id = :academicYearId
                   AND semester_id = :semesterId
                   AND deleted_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId),
                (rs, rowNum) -> rs.getObject("student_id", UUID.class));
        return new HashSet<>(ids);
    }

    @Override
    public void insert(
            UUID id,
            UUID studentId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            LocalDate enrollmentDate,
            EnrollmentStatus status,
            UUID actorId) {
        jdbc.update(
                """
                INSERT INTO enrollments (
                    id, student_id, course_id, academic_year_id, semester_id,
                    section_id, enrollment_date, status, updated_by)
                VALUES (
                    :id, :studentId, :courseId, :academicYearId, :semesterId,
                    :sectionId, :enrollmentDate, :status, :updatedBy)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("studentId", studentId)
                        .addValue("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId)
                        .addValue("sectionId", sectionId)
                        .addValue("enrollmentDate",
                                enrollmentDate == null ? null : Date.valueOf(enrollmentDate))
                        .addValue("status", status.name())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void updateStatus(UUID enrollmentId, EnrollmentStatus status, UUID actorId) {
        jdbc.update(
                """
                UPDATE enrollments
                   SET status = :status,
                       updated_by = :updatedBy
                 WHERE id = :id
                   AND deleted_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("id", enrollmentId)
                        .addValue("status", status.name())
                        .addValue("updatedBy", actorId));
    }

    private static CourseEnrollment mapRow(ResultSet rs, int rowNum) throws SQLException {
        Date enrollmentDate = rs.getDate("enrollment_date");
        return new CourseEnrollment(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getString("usn"),
                rs.getString("full_name"),
                StudentStatus.valueOf(rs.getString("student_status")),
                rs.getObject("department_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                enrollmentDate == null ? null : enrollmentDate.toLocalDate(),
                EnrollmentStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
