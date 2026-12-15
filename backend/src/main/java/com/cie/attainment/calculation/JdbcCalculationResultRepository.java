package com.cie.attainment.calculation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCalculationResultRepository implements CalculationResultRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public JdbcCalculationResultRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public void insertStudentCoResults(List<StudentCoResultRecord> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO student_co_results (
                    id, calculation_run_id, policy_version_id, student_id, course_id, course_outcome_id,
                    academic_year_id, semester_id, earned_marks, max_marks, percentage_exact, percentage,
                    mapped_question_count, explanation, created_at, updated_at)
                VALUES (
                    :id, :calculationRunId, :policyVersionId, :studentId, :courseId, :courseOutcomeId,
                    :academicYearId, :semesterId, :earnedMarks, :maxMarks, :percentageExact, :percentage,
                    :mappedQuestionCount, CAST(:explanation AS jsonb), :createdAt, :updatedAt)
                """;
        MapSqlParameterSource[] batch = rows.stream().map(r -> new MapSqlParameterSource()
                .addValue("id", r.id())
                .addValue("calculationRunId", r.calculationRunId())
                .addValue("policyVersionId", r.policyVersionId())
                .addValue("studentId", r.studentId())
                .addValue("courseId", r.courseId())
                .addValue("courseOutcomeId", r.courseOutcomeId())
                .addValue("academicYearId", r.academicYearId())
                .addValue("semesterId", r.semesterId())
                .addValue("earnedMarks", r.earnedMarks())
                .addValue("maxMarks", r.maxMarks())
                .addValue("percentageExact", r.percentageExact())
                .addValue("percentage", r.percentage())
                .addValue("mappedQuestionCount", r.mappedQuestionCount())
                .addValue("explanation", writeJson(r.explanation()))
                .addValue("createdAt", Timestamp.from(r.createdAt()))
                .addValue("updatedAt", Timestamp.from(r.updatedAt()))).toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    @Override
    public void insertCourseCoAttainments(List<CourseCoAttainmentRecord> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO course_co_attainment (
                    id, calculation_run_id, policy_version_id, course_id, course_outcome_id,
                    academic_year_id, semester_id, co_number, co_code, target_level,
                    formative_percent, formative_level, summative_percent, summative_level,
                    direct_attainment, indirect_percent, indirect_level, final_attainment,
                    students_counted, students_meeting_target, gap_to_target, calculation_trace,
                    created_at, updated_at)
                VALUES (
                    :id, :calculationRunId, :policyVersionId, :courseId, :courseOutcomeId,
                    :academicYearId, :semesterId, :coNumber, :coCode, :targetLevel,
                    :formativePercent, :formativeLevel, :summativePercent, :summativeLevel,
                    :directAttainment, :indirectPercent, :indirectLevel, :finalAttainment,
                    :studentsCounted, :studentsMeetingTarget, :gapToTarget, CAST(:calculationTrace AS jsonb),
                    :createdAt, :updatedAt)
                """;
        MapSqlParameterSource[] batch = rows.stream().map(r -> new MapSqlParameterSource()
                .addValue("id", r.id())
                .addValue("calculationRunId", r.calculationRunId())
                .addValue("policyVersionId", r.policyVersionId())
                .addValue("courseId", r.courseId())
                .addValue("courseOutcomeId", r.courseOutcomeId())
                .addValue("academicYearId", r.academicYearId())
                .addValue("semesterId", r.semesterId())
                .addValue("coNumber", r.coNumber())
                .addValue("coCode", r.coCode())
                .addValue("targetLevel", r.targetLevel())
                .addValue("formativePercent", r.formativePercent())
                .addValue("formativeLevel", r.formativeLevel())
                .addValue("summativePercent", r.summativePercent())
                .addValue("summativeLevel", r.summativeLevel())
                .addValue("directAttainment", r.directAttainment())
                .addValue("indirectPercent", r.indirectPercent())
                .addValue("indirectLevel", r.indirectLevel())
                .addValue("finalAttainment", r.finalAttainment())
                .addValue("studentsCounted", r.studentsCounted())
                .addValue("studentsMeetingTarget", r.studentsMeetingTarget())
                .addValue("gapToTarget", r.gapToTarget())
                .addValue("calculationTrace", writeJson(r.calculationTrace()))
                .addValue("createdAt", Timestamp.from(r.createdAt()))
                .addValue("updatedAt", Timestamp.from(r.updatedAt()))).toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    @Override
    public List<CourseCoAttainmentRecord> findCoAttainmentsByRun(UUID courseId, UUID runId) {
        String sql = """
                SELECT * FROM course_co_attainment
                WHERE course_id = :courseId AND calculation_run_id = :runId
                ORDER BY co_number, co_code, id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("courseId", courseId).addValue("runId", runId), coAttainmentMapper());
    }

    @Override
    public Optional<CourseCoAttainmentRecord> findCoAttainment(UUID courseId, UUID runId, UUID courseOutcomeId) {
        String sql = """
                SELECT * FROM course_co_attainment
                WHERE course_id = :courseId AND calculation_run_id = :runId AND course_outcome_id = :coId
                """;
        List<CourseCoAttainmentRecord> rows = jdbc.query(sql,
                new MapSqlParameterSource("courseId", courseId).addValue("runId", runId).addValue("coId", courseOutcomeId),
                coAttainmentMapper());
        return rows.stream().findFirst();
    }

    @Override
    public List<StudentCoResultRecord> findStudentCoResults(UUID courseId, UUID runId, UUID courseOutcomeId) {
        String sql = """
                SELECT * FROM student_co_results
                WHERE course_id = :courseId AND calculation_run_id = :runId AND course_outcome_id = :coId
                ORDER BY student_id, id
                """;
        return jdbc.query(sql,
                new MapSqlParameterSource("courseId", courseId).addValue("runId", runId).addValue("coId", courseOutcomeId),
                studentCoMapper());
    }

    @Override
    public Optional<CourseContext> findCourseContext(UUID courseId) {
        String sql = """
                SELECT c.id AS course_id, c.department_id, d.institution_id,
                       (SELECT ay.id FROM academic_years ay WHERE ay.institution_id = d.institution_id AND ay.is_current = true ORDER BY ay.start_date DESC LIMIT 1) AS academic_year_id,
                       (SELECT s.id FROM semesters s JOIN academic_years ay2 ON ay2.id = s.academic_year_id
                         WHERE ay2.institution_id = d.institution_id AND s.is_current = true ORDER BY s.start_date DESC LIMIT 1) AS semester_id
                FROM courses c
                JOIN departments d ON d.id = c.department_id
                WHERE c.id = :courseId
                """;
        List<CourseContext> rows = jdbc.query(sql, new MapSqlParameterSource("courseId", courseId), (rs, n) ->
                new CourseContext(
                        rs.getObject("course_id", UUID.class),
                        rs.getObject("department_id", UUID.class),
                        rs.getObject("institution_id", UUID.class),
                        rs.getObject("academic_year_id", UUID.class),
                        rs.getObject("semester_id", UUID.class)));
        return rows.stream().findFirst();
    }

    private RowMapper<StudentCoResultRecord> studentCoMapper() {
        return (rs, rowNum) -> new StudentCoResultRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("calculation_run_id", UUID.class),
                rs.getObject("policy_version_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("course_outcome_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getBigDecimal("earned_marks"),
                rs.getBigDecimal("max_marks"),
                rs.getBigDecimal("percentage_exact"),
                rs.getBigDecimal("percentage"),
                rs.getInt("mapped_question_count"),
                readJson(rs.getString("explanation")),
                toInstant(rs, "created_at"),
                toInstant(rs, "updated_at"));
    }

    private RowMapper<CourseCoAttainmentRecord> coAttainmentMapper() {
        return (rs, rowNum) -> new CourseCoAttainmentRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("calculation_run_id", UUID.class),
                rs.getObject("policy_version_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("course_outcome_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getInt("co_number"),
                rs.getString("co_code"),
                rs.getBigDecimal("target_level"),
                rs.getBigDecimal("formative_percent"),
                rs.getBigDecimal("formative_level"),
                rs.getBigDecimal("summative_percent"),
                rs.getBigDecimal("summative_level"),
                rs.getBigDecimal("direct_attainment"),
                rs.getBigDecimal("indirect_percent"),
                rs.getBigDecimal("indirect_level"),
                rs.getBigDecimal("final_attainment"),
                rs.getInt("students_counted"),
                rs.getInt("students_meeting_target"),
                rs.getBigDecimal("gap_to_target"),
                readJson(rs.getString("calculation_trace")),
                toInstant(rs, "created_at"),
                toInstant(rs, "updated_at"));
    }

    private String writeJson(Map<String, Object> value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Could not serialize calculation JSON", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readJson(String value) {
        if (value == null || value.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(value, Map.class);
        } catch (JsonProcessingException e) {
            return Map.of("raw", value);
        }
    }

    private Instant toInstant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toInstant();
    }
}
