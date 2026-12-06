package com.cie.attainment.institution;

import com.cie.attainment.common.persistence.SqlSort;
import java.time.LocalDate;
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
 * Explicit JDBC implementation over {@code semesters}.
 *
 * <p>Queries join {@code academic_years} to scope every row by the caller's institution. The
 * optional academic-year filter is appended only when supplied, so a {@code null} bind parameter is
 * never sent to PostgreSQL.</p>
 */
@Repository
public class JdbcSemesterRepository implements SemesterRepository {

    private static final String COLUMNS =
            "s.id, s.academic_year_id, s.semester_number, s.start_date, s.end_date,"
                    + " s.created_at, s.updated_at";

    private static final String FROM =
            " FROM semesters s JOIN academic_years y ON y.id = s.academic_year_id"
                    + " WHERE y.institution_id = :institutionId"
                    + " AND s.deleted_at IS NULL AND y.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "s.id",
            "academicYearId", "s.academic_year_id",
            "semesterNumber", "s.semester_number",
            "startDate", "s.start_date",
            "endDate", "s.end_date",
            "createdAt", "s.created_at",
            "updatedAt", "s.updated_at");

    private static final RowMapper<Semester> ROW_MAPPER = (rs, rowNum) -> new Semester(
            rs.getObject("id", UUID.class),
            rs.getObject("academic_year_id", UUID.class),
            rs.getInt("semester_number"),
            rs.getObject("start_date", LocalDate.class),
            rs.getObject("end_date", LocalDate.class),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcSemesterRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Semester> findPage(UUID institutionId, UUID academicYearId, Pageable pageable) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String where = FROM;
        if (academicYearId != null) {
            where = where + " AND s.academic_year_id = :academicYearId";
            parameters.addValue("academicYearId", academicYearId);
        }

        List<Semester> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<Semester> findById(UUID institutionId, UUID id) {
        List<Semester> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND s.id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByNumber(UUID academicYearId, int semesterNumber) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM semesters"
                        + " WHERE academic_year_id = :academicYearId"
                        + " AND semester_number = :semesterNumber AND deleted_at IS NULL)",
                new MapSqlParameterSource("academicYearId", academicYearId)
                        .addValue("semesterNumber", semesterNumber),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(Semester semester, UUID actorId) {
        jdbc.update(
                "INSERT INTO semesters"
                        + " (id, academic_year_id, semester_number, start_date, end_date, updated_by)"
                        + " VALUES (:id, :academicYearId, :semesterNumber, :startDate, :endDate,"
                        + " :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", semester.id())
                        .addValue("academicYearId", semester.academicYearId())
                        .addValue("semesterNumber", semester.semesterNumber())
                        .addValue("startDate", semester.startDate())
                        .addValue("endDate", semester.endDate())
                        .addValue("updatedBy", actorId));
    }
}
