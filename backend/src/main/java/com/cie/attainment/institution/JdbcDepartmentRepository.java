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

/** Explicit JDBC implementation over the provisional {@code departments} table. */
@Repository
public class JdbcDepartmentRepository implements DepartmentRepository {

    private static final String COLUMNS =
            "id, institution_id, name, code, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "name", "name",
            "code", "code",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private static final RowMapper<Department> ROW_MAPPER = (rs, rowNum) -> new Department(
            rs.getObject("id", UUID.class),
            rs.getObject("institution_id", UUID.class),
            rs.getString("name"),
            rs.getString("code"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcDepartmentRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Department> findPage(UUID institutionId, Pageable pageable) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String sql = "SELECT " + COLUMNS + " FROM departments"
                + " WHERE institution_id = :institutionId AND deleted_at IS NULL"
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<Department> rows = jdbc.query(sql, parameters, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject(
                        "SELECT count(*) FROM departments"
                                + " WHERE institution_id = :institutionId AND deleted_at IS NULL",
                        parameters,
                        Long.class),
                0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public List<Department> findAll(UUID institutionId) {
        return jdbc.query(
                "SELECT " + COLUMNS + " FROM departments"
                        + " WHERE institution_id = :institutionId AND deleted_at IS NULL"
                        + " ORDER BY code ASC, id ASC",
                new MapSqlParameterSource("institutionId", institutionId),
                ROW_MAPPER);
    }

    @Override
    public Optional<Department> findById(UUID institutionId, UUID id) {
        List<Department> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM departments"
                        + " WHERE institution_id = :institutionId AND id = :id"
                        + " AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByCode(UUID institutionId, String code) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM departments"
                        + " WHERE institution_id = :institutionId AND code = :code"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("institutionId", institutionId).addValue("code", code),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(Department department, UUID actorId) {
        jdbc.update(
                "INSERT INTO departments (id, institution_id, name, code, updated_by)"
                        + " VALUES (:id, :institutionId, :name, :code, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", department.id())
                        .addValue("institutionId", department.institutionId())
                        .addValue("name", department.name())
                        .addValue("code", department.code())
                        .addValue("updatedBy", actorId));
    }
}
