package com.cie.attainment.institution;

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
 * Explicit JDBC implementation over {@code sections}.
 *
 * <p>The join to {@code departments} scopes every row to the caller's institution. Optional filters
 * are appended only when supplied.</p>
 */
@Repository
public class JdbcSectionRepository implements SectionRepository {

    private static final String COLUMNS =
            "sec.id, sec.department_id, sec.academic_year_id, sec.semester_id,"
                    + " sec.section_name, sec.created_at, sec.updated_at";

    private static final String FROM =
            " FROM sections sec"
                    + " JOIN departments d ON d.id = sec.department_id"
                    + " JOIN academic_years y ON y.id = sec.academic_year_id"
                    + " WHERE d.institution_id = :institutionId"
                    + " AND sec.deleted_at IS NULL AND d.deleted_at IS NULL"
                    + " AND y.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "sec.id",
            "name", "sec.section_name",
            "createdAt", "sec.created_at",
            "updatedAt", "sec.updated_at");

    private static final RowMapper<Section> ROW_MAPPER = (rs, rowNum) -> new Section(
            rs.getObject("id", UUID.class),
            rs.getObject("department_id", UUID.class),
            rs.getObject("academic_year_id", UUID.class),
            rs.getObject("semester_id", UUID.class),
            rs.getString("section_name"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcSectionRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Section> findPage(
            UUID institutionId,
            UUID departmentId,
            UUID academicYearId,
            UUID semesterId,
            Pageable pageable) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(FROM);
        appendFilter(where, parameters, "sec.department_id", "departmentId", departmentId);
        appendFilter(where, parameters, "sec.academic_year_id", "academicYearId", academicYearId);
        appendFilter(where, parameters, "sec.semester_id", "semesterId", semesterId);

        List<Section> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<Section> findById(UUID institutionId, UUID id) {
        List<Section> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND sec.id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean exists(UUID departmentId, UUID academicYearId, UUID semesterId, String name) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM sections"
                        + " WHERE department_id = :departmentId"
                        + " AND academic_year_id = :academicYearId"
                        + " AND semester_id = :semesterId AND section_name = :name"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("departmentId", departmentId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId)
                        .addValue("name", name),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(Section section, UUID actorId) {
        jdbc.update(
                "INSERT INTO sections"
                        + " (id, department_id, academic_year_id, semester_id, section_name,"
                        + " updated_by)"
                        + " VALUES (:id, :departmentId, :academicYearId, :semesterId, :name,"
                        + " :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", section.id())
                        .addValue("departmentId", section.departmentId())
                        .addValue("academicYearId", section.academicYearId())
                        .addValue("semesterId", section.semesterId())
                        .addValue("name", section.name())
                        .addValue("updatedBy", actorId));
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
