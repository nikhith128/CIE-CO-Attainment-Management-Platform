package com.cie.attainment.assessment;

import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation over {@code question_choice_groups}. */
@Repository
public class JdbcQuestionChoiceGroupRepository implements QuestionChoiceGroupRepository {

    private static final String COLUMNS =
            "id, assessment_id, group_no, group_name, selection_rule, pick_count,"
                    + " rule_definition::text AS rule_definition_json, instructions,"
                    + " created_at, updated_at";

    private static final RowMapper<QuestionChoiceGroup> ROW_MAPPER = (rs, rowNum) ->
            new QuestionChoiceGroup(
                    rs.getObject("id", UUID.class),
                    rs.getObject("assessment_id", UUID.class),
                    rs.getInt("group_no"),
                    rs.getString("group_name"),
                    SelectionRule.valueOf(rs.getString("selection_rule")),
                    rs.getObject("pick_count", Integer.class),
                    rs.getString("rule_definition_json"),
                    rs.getString("instructions"),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcQuestionChoiceGroupRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<QuestionChoiceGroup> findByAssessmentId(UUID assessmentId) {
        return jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM question_choice_groups"
                        + " WHERE assessment_id = :assessmentId AND deleted_at IS NULL"
                        + " ORDER BY group_no ASC, id ASC",
                new MapSqlParameterSource("assessmentId", assessmentId),
                ROW_MAPPER);
    }

    @Override
    public Optional<QuestionChoiceGroup> findByIdAndAssessmentId(UUID id, UUID assessmentId) {
        List<QuestionChoiceGroup> rows = jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM question_choice_groups"
                        + " WHERE id = :id AND assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource("id", id).addValue("assessmentId", assessmentId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean isReferencedByActiveQuestion(UUID assessmentId, UUID groupId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM assessment_questions"
                        + " WHERE assessment_id = :assessmentId"
                        + "   AND choice_group_id = :groupId"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource("assessmentId", assessmentId).addValue("groupId", groupId),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public void insert(QuestionChoiceGroup group, UUID actorId) {
        jdbc.update(
                "INSERT INTO question_choice_groups (id, assessment_id, group_no, group_name,"
                        + " selection_rule, pick_count, rule_definition, instructions, updated_by)"
                        + " VALUES (:id, :assessmentId, :groupNo, :groupName, :selectionRule,"
                        + " :pickCount, CAST(:ruleDefinition AS jsonb), :instructions, :actorId)",
                new MapSqlParameterSource()
                        .addValue("id", group.id())
                        .addValue("assessmentId", group.assessmentId())
                        .addValue("groupNo", group.groupNo())
                        .addValue("groupName", group.groupName())
                        .addValue("selectionRule", group.selectionRule().name())
                        .addValue("pickCount", group.pickCount(), Types.SMALLINT)
                        .addValue(
                                "ruleDefinition",
                                group.ruleDefinitionJson() == null
                                        ? "{}"
                                        : group.ruleDefinitionJson())
                        .addValue("instructions", group.instructions(), Types.VARCHAR)
                        .addValue("actorId", actorId));
    }

    @Override
    public void update(QuestionChoiceGroup group, UUID actorId) {
        jdbc.update(
                "UPDATE question_choice_groups"
                        + " SET group_no = :groupNo,"
                        + "     group_name = :groupName,"
                        + "     selection_rule = :selectionRule,"
                        + "     pick_count = :pickCount,"
                        + "     rule_definition = CAST(:ruleDefinition AS jsonb),"
                        + "     instructions = :instructions,"
                        + "     updated_by = :actorId"
                        + " WHERE id = :id AND assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", group.id())
                        .addValue("assessmentId", group.assessmentId())
                        .addValue("groupNo", group.groupNo())
                        .addValue("groupName", group.groupName())
                        .addValue("selectionRule", group.selectionRule().name())
                        .addValue("pickCount", group.pickCount(), Types.SMALLINT)
                        .addValue(
                                "ruleDefinition",
                                group.ruleDefinitionJson() == null
                                        ? "{}"
                                        : group.ruleDefinitionJson())
                        .addValue("instructions", group.instructions(), Types.VARCHAR)
                        .addValue("actorId", actorId));
    }

    @Override
    public void softDelete(UUID id, UUID assessmentId, UUID actorId) {
        jdbc.update(
                "UPDATE question_choice_groups SET deleted_at = now(), updated_by = :actorId"
                        + " WHERE id = :id AND assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("assessmentId", assessmentId)
                        .addValue("actorId", actorId));
    }
}
