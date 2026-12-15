package com.cie.attainment.assessment;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Append-only JDBC implementation over {@code question_co_mapping}. */
@Repository
public class JdbcQuestionCoMappingRepository implements QuestionCoMappingRepository {

    private static final String COLUMNS =
            "m.id, m.question_id, aq.question_label, m.course_outcome_id, co.co_code,"
                    + " m.mapping_weight, m.version_no, m.supersedes_id, m.effective_from,"
                    + " m.superseded_at, m.change_reason, m.created_at, m.updated_at";

    private static final String FROM =
            " FROM question_co_mapping m"
                    + " JOIN assessment_questions aq ON aq.id = m.question_id"
                    + " JOIN course_outcomes co ON co.id = m.course_outcome_id"
                    + " WHERE m.superseded_at IS NULL"
                    + "   AND aq.deleted_at IS NULL AND co.deleted_at IS NULL";

    private static final RowMapper<QuestionCoMapping> ROW_MAPPER = (rs, rowNum) ->
            new QuestionCoMapping(
                    rs.getObject("id", UUID.class),
                    rs.getObject("question_id", UUID.class),
                    rs.getString("question_label"),
                    rs.getObject("course_outcome_id", UUID.class),
                    rs.getString("co_code"),
                    rs.getBigDecimal("mapping_weight"),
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

    public JdbcQuestionCoMappingRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<QuestionCoMapping> findActiveByAssessmentId(UUID assessmentId) {
        return jdbc.query(
                "SELECT " + COLUMNS + FROM
                        + " AND aq.assessment_id = :assessmentId"
                        + " ORDER BY aq.sequence_no ASC, co.co_number ASC, m.id ASC",
                new MapSqlParameterSource("assessmentId", assessmentId),
                ROW_MAPPER);
    }

    @Override
    public List<QuestionCoMapping> findActiveByQuestionId(UUID questionId) {
        return jdbc.query(
                "SELECT " + COLUMNS + FROM
                        + " AND m.question_id = :questionId"
                        + " ORDER BY co.co_number ASC, m.id ASC",
                new MapSqlParameterSource("questionId", questionId),
                ROW_MAPPER);
    }

    @Override
    public Optional<QuestionCoMapping> findActiveByQuestionAndCo(
            UUID questionId, UUID courseOutcomeId) {
        List<QuestionCoMapping> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM
                        + " AND m.question_id = :questionId"
                        + " AND m.course_outcome_id = :courseOutcomeId",
                new MapSqlParameterSource()
                        .addValue("questionId", questionId)
                        .addValue("courseOutcomeId", courseOutcomeId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public int maxVersionNo(UUID questionId, UUID courseOutcomeId) {
        Integer max = jdbc.queryForObject(
                "SELECT coalesce(max(version_no), 0)"
                        + " FROM question_co_mapping"
                        + " WHERE question_id = :questionId"
                        + "   AND course_outcome_id = :courseOutcomeId",
                new MapSqlParameterSource()
                        .addValue("questionId", questionId)
                        .addValue("courseOutcomeId", courseOutcomeId),
                Integer.class);
        return max == null ? 0 : max;
    }

    @Override
    public void closeMapping(UUID id, Instant supersededAt, UUID actorId) {
        jdbc.update(
                "UPDATE question_co_mapping"
                        + " SET superseded_at = GREATEST(:supersededAt, effective_from),"
                        + "     updated_by = :actorId"
                        + " WHERE id = :id AND superseded_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("supersededAt", Timestamp.from(supersededAt))
                        .addValue("actorId", actorId));
    }

    @Override
    public void insert(QuestionCoMapping mapping, UUID actorId) {
        jdbc.update(
                "INSERT INTO question_co_mapping (id, question_id, course_outcome_id,"
                        + " mapping_weight, version_no, supersedes_id, effective_from,"
                        + " change_reason, updated_by)"
                        + " VALUES (:id, :questionId, :courseOutcomeId, :mappingWeight,"
                        + " :versionNo, :supersedesId, :effectiveFrom, :changeReason, :actorId)",
                new MapSqlParameterSource()
                        .addValue("id", mapping.id())
                        .addValue("questionId", mapping.questionId())
                        .addValue("courseOutcomeId", mapping.courseOutcomeId())
                        .addValue("mappingWeight", mapping.mappingWeight())
                        .addValue("versionNo", mapping.versionNo())
                        .addValue("supersedesId", mapping.supersedesId(), Types.OTHER)
                        .addValue("effectiveFrom", Timestamp.from(mapping.effectiveFrom()))
                        .addValue("changeReason", mapping.changeReason(), Types.VARCHAR)
                        .addValue("actorId", actorId));
    }
}
