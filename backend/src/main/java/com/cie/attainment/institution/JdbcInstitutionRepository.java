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

/** Explicit JDBC implementation over {@code institutions}. */
@Repository
public class JdbcInstitutionRepository implements InstitutionRepository {

    private static final String COLUMNS =
            "id, name, code, address, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "name", "name",
            "code", "code",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private static final RowMapper<Institution> ROW_MAPPER = (rs, rowNum) -> new Institution(
            rs.getObject("id", UUID.class),
            rs.getString("name"),
            rs.getString("code"),
            rs.getString("address"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcInstitutionRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Institution> findPageById(UUID institutionId, Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String sql = "SELECT " + COLUMNS + " FROM institutions"
                + " WHERE id = :id AND deleted_at IS NULL"
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<Institution> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject(
                        "SELECT count(*) FROM institutions WHERE id = :id AND deleted_at IS NULL",
                        params,
                        Long.class),
                0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<Institution> findById(UUID institutionId) {
        List<Institution> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM institutions WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("id", institutionId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByCode(String code) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM institutions WHERE code = :code AND deleted_at IS NULL)",
                new MapSqlParameterSource("code", code),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(Institution institution, UUID actorId) {
        jdbc.update(
                "INSERT INTO institutions (id, name, code, address, updated_by)"
                        + " VALUES (:id, :name, :code, :address, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", institution.id())
                        .addValue("name", institution.name())
                        .addValue("code", institution.code())
                        .addValue("address", institution.address())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void update(Institution institution, UUID actorId) {
        jdbc.update(
                "UPDATE institutions SET name = :name, address = :address, updated_by = :updatedBy"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", institution.id())
                        .addValue("name", institution.name())
                        .addValue("address", institution.address())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void seedDefaults(UUID institutionId) {
        jdbc.query(
                "SELECT seed_institution_defaults(:institutionId)",
                new MapSqlParameterSource("institutionId", institutionId),
                rs -> {
                    // Void PostgreSQL function; row exists only to invoke it.
                });
    }
}
