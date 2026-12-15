package com.cie.attainment.course;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Append-only JDBC implementation over {@code co_po_mappings}. */
@Repository
public class JdbcCoPoMappingRepository implements CoPoMappingRepository {

    private static final String COLUMNS =
            "m.id, m.course_outcome_id, co.co_code,"
                    + " m.program_outcome_id, po.po_code,"
                    + " m.program_specific_outcome_id, pso.pso_code,"
                    + " m.strength, m.version_no, m.supersedes_id,"
                    + " m.effective_from, m.superseded_at, m.change_reason,"
                    + " m.created_at, m.updated_at";

    private static final String FROM =
            " FROM co_po_mappings m"
                    + " JOIN course_outcomes co ON co.id = m.course_outcome_id"
                    + " JOIN courses c ON c.id = co.course_id"
                    + " JOIN departments d ON d.id = c.department_id"
                    + " LEFT JOIN program_outcomes po ON po.id = m.program_outcome_id"
                    + " LEFT JOIN program_specific_outcomes pso ON pso.id = m.program_specific_outcome_id"
                    + " WHERE d.institution_id = :institutionId"
                    + "   AND co.course_id = :courseId"
                    + "   AND co.deleted_at IS NULL AND c.deleted_at IS NULL AND d.deleted_at IS NULL";

    private static final RowMapper<CoPoMapping> ROW_MAPPER = (rs, rowNum) -> new CoPoMapping(
            rs.getObject("id", UUID.class),
            rs.getObject("course_outcome_id", UUID.class),
            rs.getString("co_code"),
            rs.getObject("program_outcome_id", UUID.class),
            rs.getString("po_code"),
            rs.getObject("program_specific_outcome_id", UUID.class),
            rs.getString("pso_code"),
            rs.getInt("strength"),
            rs.getInt("version_no"),
            rs.getObject("supersedes_id", UUID.class),
            rs.getTimestamp("effective_from").toInstant(),
            rs.getTimestamp("superseded_at") == null
                    ? null
                    : rs.getTimestamp("superseded_at").toInstant(),
            rs.getString("change_reason"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCoPoMappingRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<CoPoMapping> findActiveByCourse(UUID institutionId, UUID courseId) {
        return jdbc.query(
                "SELECT " + COLUMNS + FROM
                        + " AND m.superseded_at IS NULL"
                        + " ORDER BY co.co_number ASC, po.po_code ASC NULLS LAST, pso.pso_code ASC NULLS LAST",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("courseId", courseId),
                ROW_MAPPER);
    }

    @Override
    public List<CoPoMapping> findHistoryByCourse(UUID institutionId, UUID courseId) {
        return jdbc.query(
                "SELECT " + COLUMNS + FROM
                        + " ORDER BY co.co_number ASC, m.effective_from DESC, m.version_no DESC",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("courseId", courseId),
                ROW_MAPPER);
    }

    @Override
    public int maxVersionNo(UUID courseOutcomeId, UUID targetOutcomeId) {
        Integer max = jdbc.queryForObject(
                "SELECT coalesce(max(version_no), 0)"
                        + " FROM co_po_mappings"
                        + " WHERE course_outcome_id = :courseOutcomeId"
                        + "   AND COALESCE(program_outcome_id, program_specific_outcome_id) = :targetId",
                new MapSqlParameterSource()
                        .addValue("courseOutcomeId", courseOutcomeId)
                        .addValue("targetId", targetOutcomeId),
                Integer.class);
        return max == null ? 0 : max;
    }

    @Override
    public void closeMapping(UUID id, Instant supersededAt, UUID actorId) {
        jdbc.update(
                "UPDATE co_po_mappings"
                        + " SET superseded_at = GREATEST(:supersededAt, effective_from),"
                        + "     updated_by = :actorId"
                        + " WHERE id = :id AND superseded_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("supersededAt", Timestamp.from(supersededAt))
                        .addValue("actorId", actorId));
    }

    @Override
    public void insert(CoPoMapping mapping, UUID actorId) {
        jdbc.update(
                "INSERT INTO co_po_mappings (id, course_outcome_id, program_outcome_id,"
                        + " program_specific_outcome_id, strength, version_no, supersedes_id,"
                        + " effective_from, change_reason, updated_by)"
                        + " VALUES (:id, :courseOutcomeId, :poId, :psoId, :strength,"
                        + " :versionNo, :supersedesId, :effectiveFrom, :changeReason, :actorId)",
                new MapSqlParameterSource()
                        .addValue("id", mapping.id())
                        .addValue("courseOutcomeId", mapping.courseOutcomeId())
                        .addValue("poId", mapping.programOutcomeId(), Types.OTHER)
                        .addValue("psoId", mapping.programSpecificOutcomeId(), Types.OTHER)
                        .addValue("strength", mapping.strength())
                        .addValue("versionNo", mapping.versionNo())
                        .addValue("supersedesId", mapping.supersedesId(), Types.OTHER)
                        .addValue("effectiveFrom", Timestamp.from(mapping.effectiveFrom()))
                        .addValue("changeReason", mapping.changeReason(), Types.VARCHAR)
                        .addValue("actorId", actorId));
    }
}
