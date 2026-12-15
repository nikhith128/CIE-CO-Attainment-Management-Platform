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

/** Explicit JDBC implementation over {@code program_outcomes}. */
@Repository
public class JdbcProgramOutcomeRepository implements ProgramOutcomeRepository {

    private static final String COLUMNS =
            "id, institution_id, po_code, title, statement, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "code", "po_code",
            "title", "title",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private static final RowMapper<ProgramOutcome> ROW_MAPPER = (rs, rowNum) -> new ProgramOutcome(
            rs.getObject("id", UUID.class),
            rs.getObject("institution_id", UUID.class),
            rs.getString("po_code"),
            rs.getString("title"),
            rs.getString("statement"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcProgramOutcomeRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<ProgramOutcome> findPage(UUID institutionId, Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String sql = "SELECT " + COLUMNS + " FROM program_outcomes"
                + " WHERE institution_id = :institutionId AND deleted_at IS NULL"
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<ProgramOutcome> rows = jdbc.query(sql, params, ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject(
                        "SELECT count(*) FROM program_outcomes"
                                + " WHERE institution_id = :institutionId AND deleted_at IS NULL",
                        params,
                        Long.class),
                0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<ProgramOutcome> findById(UUID institutionId, UUID id) {
        List<ProgramOutcome> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM program_outcomes"
                        + " WHERE institution_id = :institutionId AND id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByCode(UUID institutionId, String code) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM program_outcomes"
                        + " WHERE institution_id = :institutionId AND po_code = :code"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("institutionId", institutionId).addValue("code", code),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(ProgramOutcome po, UUID actorId) {
        jdbc.update(
                "INSERT INTO program_outcomes (id, institution_id, po_code, title, statement, updated_by)"
                        + " VALUES (:id, :institutionId, :code, :title, :statement, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", po.id())
                        .addValue("institutionId", po.institutionId())
                        .addValue("code", po.code())
                        .addValue("title", po.title())
                        .addValue("statement", po.statement())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void update(ProgramOutcome po, UUID actorId) {
        jdbc.update(
                "UPDATE program_outcomes SET title = :title, statement = :statement,"
                        + " updated_by = :updatedBy"
                        + " WHERE institution_id = :institutionId AND id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("institutionId", po.institutionId())
                        .addValue("id", po.id())
                        .addValue("title", po.title())
                        .addValue("statement", po.statement())
                        .addValue("updatedBy", actorId));
    }
}
