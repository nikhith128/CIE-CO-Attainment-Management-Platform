package com.cie.attainment.assessment;

import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation over {@code assessment_questions}. */
@Repository
public class JdbcAssessmentQuestionRepository implements AssessmentQuestionRepository {

    private static final String COLUMNS =
            "id, assessment_id, choice_group_id, option_key, sequence_no, question_label,"
                    + " main_question_no, sub_label, question_text, max_marks, created_at, updated_at";

    private static final RowMapper<AssessmentQuestion> ROW_MAPPER = (rs, rowNum) ->
            new AssessmentQuestion(
                    rs.getObject("id", UUID.class),
                    rs.getObject("assessment_id", UUID.class),
                    rs.getObject("choice_group_id", UUID.class),
                    rs.getString("option_key"),
                    rs.getInt("sequence_no"),
                    rs.getString("question_label"),
                    rs.getObject("main_question_no", Integer.class),
                    rs.getString("sub_label"),
                    rs.getString("question_text"),
                    rs.getBigDecimal("max_marks"),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAssessmentQuestionRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AssessmentQuestion> findByAssessmentId(UUID assessmentId) {
        return jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM assessment_questions"
                        + " WHERE assessment_id = :assessmentId AND deleted_at IS NULL"
                        + " ORDER BY sequence_no ASC, id ASC",
                new MapSqlParameterSource("assessmentId", assessmentId),
                ROW_MAPPER);
    }

    @Override
    public Optional<AssessmentQuestion> findByIdAndAssessmentId(UUID id, UUID assessmentId) {
        List<AssessmentQuestion> rows = jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM assessment_questions"
                        + " WHERE id = :id AND assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource("id", id).addValue("assessmentId", assessmentId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsSequenceConflict(UUID assessmentId, int sequenceNo, UUID excludeId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM assessment_questions"
                        + " WHERE assessment_id = :assessmentId"
                        + "   AND sequence_no = :sequenceNo"
                        + "   AND deleted_at IS NULL"
                        + "   AND (:excludeId IS NULL OR id <> :excludeId)",
                new MapSqlParameterSource()
                        .addValue("assessmentId", assessmentId)
                        .addValue("sequenceNo", sequenceNo)
                        .addValue("excludeId", excludeId, Types.OTHER),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public boolean existsLabelConflict(UUID assessmentId, String questionLabel, UUID excludeId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM assessment_questions"
                        + " WHERE assessment_id = :assessmentId"
                        + "   AND question_label = :questionLabel"
                        + "   AND deleted_at IS NULL"
                        + "   AND (:excludeId IS NULL OR id <> :excludeId)",
                new MapSqlParameterSource()
                        .addValue("assessmentId", assessmentId)
                        .addValue("questionLabel", questionLabel)
                        .addValue("excludeId", excludeId, Types.OTHER),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public boolean hasMarks(UUID assessmentId, UUID questionId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM student_marks"
                        + " WHERE assessment_id = :assessmentId"
                        + "   AND question_id = :questionId"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource("assessmentId", assessmentId)
                        .addValue("questionId", questionId),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public void insert(AssessmentQuestion question, UUID actorId) {
        jdbc.update(
                "INSERT INTO assessment_questions (id, assessment_id, choice_group_id, option_key,"
                        + " sequence_no, question_label, main_question_no, sub_label,"
                        + " question_text, max_marks, updated_by)"
                        + " VALUES (:id, :assessmentId, :choiceGroupId, :optionKey, :sequenceNo,"
                        + " :questionLabel, :mainQuestionNo, :subLabel, :questionText,"
                        + " :maxMarks, :actorId)",
                new MapSqlParameterSource()
                        .addValue("id", question.id())
                        .addValue("assessmentId", question.assessmentId())
                        .addValue("choiceGroupId", question.choiceGroupId(), Types.OTHER)
                        .addValue("optionKey", question.optionKey(), Types.VARCHAR)
                        .addValue("sequenceNo", question.sequenceNo())
                        .addValue("questionLabel", question.questionLabel())
                        .addValue("mainQuestionNo", question.mainQuestionNo(), Types.SMALLINT)
                        .addValue("subLabel", question.subLabel(), Types.VARCHAR)
                        .addValue("questionText", question.questionText(), Types.VARCHAR)
                        .addValue("maxMarks", question.maxMarks())
                        .addValue("actorId", actorId));
    }

    @Override
    public void update(AssessmentQuestion question, UUID actorId) {
        jdbc.update(
                "UPDATE assessment_questions"
                        + " SET choice_group_id = :choiceGroupId,"
                        + "     option_key = :optionKey,"
                        + "     sequence_no = :sequenceNo,"
                        + "     question_label = :questionLabel,"
                        + "     main_question_no = :mainQuestionNo,"
                        + "     sub_label = :subLabel,"
                        + "     question_text = :questionText,"
                        + "     max_marks = :maxMarks,"
                        + "     updated_by = :actorId"
                        + " WHERE id = :id AND assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", question.id())
                        .addValue("assessmentId", question.assessmentId())
                        .addValue("choiceGroupId", question.choiceGroupId(), Types.OTHER)
                        .addValue("optionKey", question.optionKey(), Types.VARCHAR)
                        .addValue("sequenceNo", question.sequenceNo())
                        .addValue("questionLabel", question.questionLabel())
                        .addValue("mainQuestionNo", question.mainQuestionNo(), Types.SMALLINT)
                        .addValue("subLabel", question.subLabel(), Types.VARCHAR)
                        .addValue("questionText", question.questionText(), Types.VARCHAR)
                        .addValue("maxMarks", question.maxMarks())
                        .addValue("actorId", actorId));
    }

    @Override
    public void softDelete(UUID id, UUID assessmentId, UUID actorId) {
        jdbc.update(
                "UPDATE assessment_questions SET deleted_at = now(), updated_by = :actorId"
                        + " WHERE id = :id AND assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("assessmentId", assessmentId)
                        .addValue("actorId", actorId));
    }
}
