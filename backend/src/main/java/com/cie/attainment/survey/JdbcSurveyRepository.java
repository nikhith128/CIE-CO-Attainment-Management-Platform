package com.cie.attainment.survey;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSurveyRepository implements SurveyRepository {

    private static final TypeReference<List<Map<String, Object>>> SCALE_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };

    private static final String TEMPLATE_COLUMNS =
            "id, institution_id, parent_template_id, course_id, academic_year_id, semester_id,"
                    + " section_id, name, description, version_no, status, anonymity_mode,"
                    + " rating_scale::text AS rating_scale_text, opens_at, closes_at, is_default,"
                    + " created_at, updated_at";

    private static final String QUESTION_COLUMNS =
            "id, template_id, sequence_no, question_text, question_type, course_outcome_id,"
                    + " options::text AS options_text, is_required, counted_rating_values,"
                    + " include_in_attainment, created_at, updated_at";

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<SurveyTemplate> templateMapper = this::mapTemplate;
    private final RowMapper<SurveyQuestion> questionMapper = this::mapQuestion;

    public JdbcSurveyRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<SurveyTemplate> findInstitutionTemplates(UUID institutionId) {
        return jdbc.query(
                "SELECT " + TEMPLATE_COLUMNS + " FROM survey_templates"
                        + " WHERE (institution_id = :institutionId OR institution_id IS NULL)"
                        + "   AND course_id IS NULL AND deleted_at IS NULL"
                        + " ORDER BY is_default DESC, name ASC, version_no DESC",
                new MapSqlParameterSource("institutionId", institutionId),
                templateMapper);
    }

    @Override
    public List<SurveyTemplate> findCourseSurveys(UUID institutionId, UUID courseId) {
        return jdbc.query(
                "SELECT " + TEMPLATE_COLUMNS + " FROM survey_templates"
                        + " WHERE institution_id = :institutionId AND course_id = :courseId AND deleted_at IS NULL"
                        + " ORDER BY created_at DESC, id ASC",
                new MapSqlParameterSource("institutionId", institutionId).addValue("courseId", courseId),
                templateMapper);
    }

    @Override
    public Optional<SurveyTemplate> findById(UUID institutionId, UUID surveyId) {
        List<SurveyTemplate> rows = jdbc.query(
                "SELECT " + TEMPLATE_COLUMNS + " FROM survey_templates"
                        + " WHERE id = :id AND (institution_id = :institutionId OR institution_id IS NULL)"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource("id", surveyId).addValue("institutionId", institutionId),
                templateMapper);
        return rows.stream().findFirst();
    }

    @Override
    public List<SurveyQuestion> findQuestions(UUID templateId) {
        return jdbc.query(
                "SELECT " + QUESTION_COLUMNS + " FROM survey_questions"
                        + " WHERE template_id = :templateId AND deleted_at IS NULL"
                        + " ORDER BY sequence_no ASC, id ASC",
                new MapSqlParameterSource("templateId", templateId),
                questionMapper);
    }

    @Override
    public void insertTemplate(SurveyTemplate t, UUID actorId) {
        jdbc.update(
                "INSERT INTO survey_templates ("
                        + " id, institution_id, parent_template_id, course_id, academic_year_id, semester_id,"
                        + " section_id, name, description, version_no, status, anonymity_mode,"
                        + " rating_scale, opens_at, closes_at, is_default, updated_by)"
                        + " VALUES ("
                        + " :id, :institutionId, :parentTemplateId, :courseId, :academicYearId, :semesterId,"
                        + " :sectionId, :name, :description, :versionNo, :status, :anonymityMode,"
                        + " CAST(:ratingScale AS jsonb), :opensAt, :closesAt, :isDefault, :updatedBy)",
                templateParams(t, actorId));
    }

    @Override
    public void updateTemplate(SurveyTemplate t, UUID actorId) {
        jdbc.update(
                "UPDATE survey_templates SET"
                        + " name = :name,"
                        + " description = :description,"
                        + " status = :status,"
                        + " anonymity_mode = :anonymityMode,"
                        + " rating_scale = CAST(:ratingScale AS jsonb),"
                        + " opens_at = :opensAt,"
                        + " closes_at = :closesAt,"
                        + " updated_by = :updatedBy"
                        + " WHERE id = :id AND institution_id = :institutionId AND deleted_at IS NULL",
                templateParams(t, actorId));
    }

    @Override
    public void softDeleteQuestions(UUID templateId, UUID actorId) {
        jdbc.update(
                "UPDATE survey_questions SET deleted_at = now(), updated_by = :updatedBy"
                        + " WHERE template_id = :templateId AND deleted_at IS NULL",
                new MapSqlParameterSource("templateId", templateId).addValue("updatedBy", actorId, Types.OTHER));
    }

    @Override
    public void insertQuestions(List<SurveyQuestion> questions, UUID actorId) {
        if (questions == null || questions.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO survey_questions ("
                + " id, template_id, sequence_no, question_text, question_type, course_outcome_id,"
                + " options, is_required, counted_rating_values, include_in_attainment, updated_by)"
                + " VALUES ("
                + " :id, :templateId, :sequenceNo, :questionText, :questionType, :courseOutcomeId,"
                + " CAST(:options AS jsonb), :isRequired, :countedRatingValues, :includeInAttainment, :updatedBy)";
        MapSqlParameterSource[] batch = questions.stream().map(q -> new MapSqlParameterSource()
                .addValue("id", q.id())
                .addValue("templateId", q.templateId())
                .addValue("sequenceNo", q.sequenceNo())
                .addValue("questionText", q.questionText())
                .addValue("questionType", q.questionType().name())
                .addValue("courseOutcomeId", q.courseOutcomeId(), Types.OTHER)
                .addValue("options", toJson(q.options()), Types.VARCHAR)
                .addValue("isRequired", q.required())
                .addValue("countedRatingValues", q.countedRatingValues() == null
                        ? null
                        : q.countedRatingValues().stream().map(Integer::shortValue).toArray(Short[]::new), Types.ARRAY)
                .addValue("includeInAttainment", q.includeInAttainment())
                .addValue("updatedBy", actorId, Types.OTHER)).toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    @Override
    public boolean hasRespondentSubmitted(UUID templateId, UUID studentId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM survey_respondents"
                        + " WHERE template_id = :templateId AND student_id = :studentId)",
                new MapSqlParameterSource("templateId", templateId).addValue("studentId", studentId),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insertRespondent(UUID id, UUID templateId, UUID studentId, Instant submittedAt, UUID actorId) {
        jdbc.update(
                "INSERT INTO survey_respondents (id, template_id, student_id, submitted_at, updated_by)"
                        + " VALUES (:id, :templateId, :studentId, :submittedAt, :updatedBy)",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("templateId", templateId)
                        .addValue("studentId", studentId)
                        .addValue("submittedAt", Timestamp.from(submittedAt))
                        .addValue("updatedBy", actorId, Types.OTHER));
    }

    @Override
    public void insertResponses(List<SurveyResponseAnswer> answers, UUID actorId) {
        if (answers == null || answers.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO survey_responses ("
                + " id, template_id, survey_question_id, submission_id, student_id,"
                + " rating_value, text_value, choice_value, submitted_at, updated_by)"
                + " VALUES ("
                + " :id, :templateId, :questionId, :submissionId, :studentId,"
                + " :ratingValue, :textValue, :choiceValue, :submittedAt, :updatedBy)";
        MapSqlParameterSource[] batch = answers.stream().map(a -> new MapSqlParameterSource()
                .addValue("id", a.id())
                .addValue("templateId", a.templateId())
                .addValue("questionId", a.surveyQuestionId())
                .addValue("submissionId", a.submissionId())
                .addValue("studentId", a.studentId(), Types.OTHER)
                .addValue("ratingValue", a.ratingValue(), Types.SMALLINT)
                .addValue("textValue", a.textValue(), Types.VARCHAR)
                .addValue("choiceValue", a.choiceValue(), Types.VARCHAR)
                .addValue("submittedAt", Timestamp.from(a.submittedAt()))
                .addValue("updatedBy", actorId, Types.OTHER)).toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    @Override
    public List<SurveyResponseAnswer> findNamedStudentResponses(UUID templateId, UUID studentId) {
        return jdbc.query(
                "SELECT id, template_id, survey_question_id, submission_id, student_id,"
                        + " rating_value, text_value, choice_value, submitted_at"
                        + " FROM survey_responses"
                        + " WHERE template_id = :templateId AND student_id = :studentId"
                        + " ORDER BY survey_question_id",
                new MapSqlParameterSource("templateId", templateId).addValue("studentId", studentId),
                (rs, rowNum) -> new SurveyResponseAnswer(
                        rs.getObject("id", UUID.class),
                        rs.getObject("template_id", UUID.class),
                        rs.getObject("survey_question_id", UUID.class),
                        rs.getObject("submission_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("rating_value", Integer.class),
                        rs.getString("text_value"),
                        rs.getString("choice_value"),
                        rs.getTimestamp("submitted_at").toInstant()));
    }

    @Override
    public long countRespondents(UUID templateId) {
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM survey_respondents WHERE template_id = :templateId",
                new MapSqlParameterSource("templateId", templateId),
                Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Map<UUID, Map<Integer, Long>> countRatingDistribution(UUID templateId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT survey_question_id, rating_value, count(*) AS cnt"
                        + " FROM survey_responses"
                        + " WHERE template_id = :templateId AND rating_value IS NOT NULL"
                        + " GROUP BY survey_question_id, rating_value",
                new MapSqlParameterSource("templateId", templateId));
        Map<UUID, Map<Integer, Long>> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            UUID qId = (UUID) row.get("survey_question_id");
            int rating = ((Number) row.get("rating_value")).intValue();
            long cnt = ((Number) row.get("cnt")).longValue();
            result.computeIfAbsent(qId, ignored -> new LinkedHashMap<>()).put(rating, cnt);
        }
        return result;
    }

    private MapSqlParameterSource templateParams(SurveyTemplate t, UUID actorId) {
        return new MapSqlParameterSource()
                .addValue("id", t.id())
                .addValue("institutionId", t.institutionId(), Types.OTHER)
                .addValue("parentTemplateId", t.parentTemplateId(), Types.OTHER)
                .addValue("courseId", t.courseId(), Types.OTHER)
                .addValue("academicYearId", t.academicYearId(), Types.OTHER)
                .addValue("semesterId", t.semesterId(), Types.OTHER)
                .addValue("sectionId", t.sectionId(), Types.OTHER)
                .addValue("name", t.name())
                .addValue("description", t.description(), Types.VARCHAR)
                .addValue("versionNo", t.versionNo())
                .addValue("status", t.status().name())
                .addValue("anonymityMode", t.anonymityMode().name())
                .addValue("ratingScale", toJson(t.ratingScale() == null ? List.of() : t.ratingScale()))
                .addValue("opensAt", t.opensAt() == null ? null : Timestamp.from(t.opensAt()), Types.TIMESTAMP)
                .addValue("closesAt", t.closesAt() == null ? null : Timestamp.from(t.closesAt()), Types.TIMESTAMP)
                .addValue("isDefault", t.isDefault())
                .addValue("updatedBy", actorId, Types.OTHER);
    }

    private SurveyTemplate mapTemplate(ResultSet rs, int rowNum) throws SQLException {
        Timestamp opens = rs.getTimestamp("opens_at");
        Timestamp closes = rs.getTimestamp("closes_at");
        return new SurveyTemplate(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("parent_template_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                rs.getString("name"),
                rs.getString("description"),
                rs.getInt("version_no"),
                SurveyStatus.valueOf(rs.getString("status")),
                SurveyAnonymityMode.valueOf(rs.getString("anonymity_mode")),
                fromScaleJson(rs.getString("rating_scale_text")),
                opens == null ? null : opens.toInstant(),
                closes == null ? null : closes.toInstant(),
                rs.getBoolean("is_default"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private SurveyQuestion mapQuestion(ResultSet rs, int rowNum) throws SQLException {
        Array countedArr = rs.getArray("counted_rating_values");
        List<Integer> counted = null;
        if (countedArr != null) {
            Object raw = countedArr.getArray();
            if (raw instanceof Object[] objs) {
                counted = new ArrayList<>(objs.length);
                for (Object o : objs) {
                    if (o instanceof Number n) {
                        counted.add(n.intValue());
                    }
                }
            }
        }
        return new SurveyQuestion(
                rs.getObject("id", UUID.class),
                rs.getObject("template_id", UUID.class),
                rs.getInt("sequence_no"),
                rs.getString("question_text"),
                SurveyQuestionType.valueOf(rs.getString("question_type")),
                rs.getObject("course_outcome_id", UUID.class),
                fromStringListJson(rs.getString("options_text")),
                rs.getBoolean("is_required"),
                counted,
                rs.getBoolean("include_in_attainment"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to serialize survey JSON", e);
        }
    }

    private List<Map<String, Object>> fromScaleJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, SCALE_TYPE);
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private List<String> fromStringListJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, STRING_LIST_TYPE);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
