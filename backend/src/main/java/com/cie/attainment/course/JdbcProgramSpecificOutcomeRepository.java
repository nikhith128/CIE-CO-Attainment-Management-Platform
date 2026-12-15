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

/** Explicit JDBC implementation over {@code program_specific_outcomes}. */
@Repository
public class JdbcProgramSpecificOutcomeRepository implements ProgramSpecificOutcomeRepository {

    private static final String COLUMNS =
            "pso.id, pso.department_id, pso.pso_code, pso.title, pso.statement,"
                    + " pso.created_at, pso.updated_at";

    private static final String FROM =
            " FROM program_specific_outcomes pso"
                    + " JOIN departments d ON d.id = pso.department_id"
                    + " WHERE d.institution_id = :institutionId"
                    + " AND pso.deleted_at IS NULL AND d.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "pso.id",
            "code", "pso.pso_code",
            "title", "pso.title",
            "createdAt", "pso.created_at",
            "updatedAt", "pso.updated_at");

    private static final RowMapper<ProgramSpecificOutcome> ROW_MAPPER = (rs, rowNum) ->
            new ProgramSpecificOutcome(
                    rs.getObject("id", UUID.class),
                    rs.getObject("department_id", UUID.class),
                    rs.getString("pso_code"),
                    rs.getString("title"),
                    rs.getString("statement"),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcProgramSpecificOutcomeRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<ProgramSpecificOutcome> findPage(
            UUID institutionId, UUID departmentId, Pageable pageable) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(FROM);
        if (departmentId != null) {
            params.addValue("departmentId", departmentId);
            where.append(" AND pso.department_id = :departmentId");
        }

        String sql = "SELECT " + COLUMNS + where
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<ProgramSpecificOutcome> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<ProgramSpecificOutcome> findById(UUID institutionId, UUID id) {
        List<ProgramSpecificOutcome> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND pso.id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByCode(UUID departmentId, String code) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM program_specific_outcomes"
                        + " WHERE department_id = :departmentId AND pso_code = :code"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("departmentId", departmentId).addValue("code", code),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(ProgramSpecificOutcome pso, UUID actorId) {
        jdbc.update(
                "INSERT INTO program_specific_outcomes"
                        + " (id, department_id, pso_code, title, statement, updated_by)"
                        + " VALUES (:id, :departmentId, :code, :title, :statement, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", pso.id())
                        .addValue("departmentId", pso.departmentId())
                        .addValue("code", pso.code())
                        .addValue("title", pso.title())
                        .addValue("statement", pso.statement())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void update(ProgramSpecificOutcome pso, UUID actorId) {
        jdbc.update(
                "UPDATE program_specific_outcomes SET title = :title, statement = :statement,"
                        + " updated_by = :updatedBy"
                        + " WHERE department_id = :departmentId AND id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("departmentId", pso.departmentId())
                        .addValue("id", pso.id())
                        .addValue("title", pso.title())
                        .addValue("statement", pso.statement())
                        .addValue("updatedBy", actorId));
    }
}
