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

/** Explicit JDBC implementation over the provisional {@code academic_years} table. */
@Repository
public class JdbcAcademicYearRepository implements AcademicYearRepository {

    private static final String COLUMNS =
            "id, institution_id, year_name, start_date, end_date, status, created_at, updated_at";

    private static final String FROM =
            " FROM academic_years WHERE institution_id = :institutionId AND deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "yearName", "year_name",
            "startDate", "start_date",
            "endDate", "end_date",
            "status", "status",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private static final RowMapper<AcademicYear> ROW_MAPPER = (rs, rowNum) -> new AcademicYear(
            rs.getObject("id", UUID.class),
            rs.getObject("institution_id", UUID.class),
            rs.getString("year_name"),
            rs.getObject("start_date", LocalDate.class),
            rs.getObject("end_date", LocalDate.class),
            AcademicYearStatus.valueOf(rs.getString("status")),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAcademicYearRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<AcademicYear> findPage(UUID institutionId, Pageable pageable) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        List<AcademicYear> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + FROM, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<AcademicYear> findById(UUID institutionId, UUID id) {
        List<AcademicYear> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByYearName(UUID institutionId, String yearName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1" + FROM + " AND year_name = :yearName)",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("yearName", yearName),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(AcademicYear academicYear, UUID actorId) {
        jdbc.update(
                "INSERT INTO academic_years"
                        + " (id, institution_id, year_name, start_date, end_date, status, updated_by)"
                        + " VALUES (:id, :institutionId, :yearName, :startDate, :endDate,"
                        + " :status, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", academicYear.id())
                        .addValue("institutionId", academicYear.institutionId())
                        .addValue("yearName", academicYear.yearName())
                        .addValue("startDate", academicYear.startDate())
                        .addValue("endDate", academicYear.endDate())
                        .addValue("status", academicYear.status().name())
                        .addValue("updatedBy", actorId));
    }
}
