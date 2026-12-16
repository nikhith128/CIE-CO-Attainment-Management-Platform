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
                    academic_year_id, semester_id, students_counted, students_meeting_target,
                    formative_percent, formative_level, summative_percent, summative_level,
                    direct_value, indirect_percent, indirect_level, final_value,
                    calculation_trace, calculated_at, created_at, updated_at)
                VALUES (
                    :id, :calculationRunId, :policyVersionId, :courseId, :courseOutcomeId,
                    :academicYearId, :semesterId, :studentsCounted, :studentsMeetingTarget,
                    :formativePercent, :formativeLevel, :summativePercent, :summativeLevel,
                    :directValue, :indirectPercent, :indirectLevel, :finalValue,
                    CAST(:calculationTrace AS jsonb), :calculatedAt, :createdAt, :updatedAt)
                """;
        MapSqlParameterSource[] batch = rows.stream().map(r -> new MapSqlParameterSource()
                .addValue("id", r.id())
                .addValue("calculationRunId", r.calculationRunId())
                .addValue("policyVersionId", r.policyVersionId())
                .addValue("courseId", r.courseId())
                .addValue("courseOutcomeId", r.courseOutcomeId())
                .addValue("academicYearId", r.academicYearId())
                .addValue("semesterId", r.semesterId())
                .addValue("studentsCounted", r.studentsCounted())
                .addValue("studentsMeetingTarget", r.studentsMeetingTarget())
                .addValue("formativePercent", r.formativePercent())
                .addValue("formativeLevel", r.formativeLevel())
                .addValue("summativePercent", r.summativePercent())
                .addValue("summativeLevel", r.summativeLevel())
                .addValue("directValue", r.directAttainment())
                .addValue("indirectPercent", r.indirectPercent())
                .addValue("indirectLevel", r.indirectLevel())
                .addValue("finalValue", r.finalAttainment())
                .addValue("calculationTrace", writeJson(r.calculationTrace()))
                .addValue("calculatedAt", Timestamp.from(r.createdAt()))
                .addValue("createdAt", Timestamp.from(r.createdAt()))
                .addValue("updatedAt", Timestamp.from(r.updatedAt()))).toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    @Override
    public List<CourseCoAttainmentRecord> findCoAttainmentsByRun(UUID courseId, UUID runId) {
        String sql = """
                SELECT cca.id, cca.calculation_run_id, cca.policy_version_id, cca.course_id,
                       cca.course_outcome_id, cca.academic_year_id, cca.semester_id,
                       co.co_number, co.co_code,
                       COALESCE(co.target_value, cpv.target_student_score_pct) AS target_percent,
                       cca.formative_percent, cca.formative_level, cca.summative_percent, cca.summative_level,
                       cca.direct_value, cca.indirect_percent, cca.indirect_level, cca.final_value,
                       cca.students_counted, cca.students_meeting_target,
                       cca.calculation_trace::text AS calculation_trace_text,
                       cca.created_at, cca.updated_at
                FROM course_co_attainment cca
                JOIN course_outcomes co ON co.id = cca.course_outcome_id
                JOIN calculation_policy_versions cpv ON cpv.id = cca.policy_version_id
                WHERE cca.course_id = :courseId AND cca.calculation_run_id = :runId
                ORDER BY co.co_number, co.co_code, cca.id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("courseId", courseId).addValue("runId", runId), coAttainmentMapper());
    }

    @Override
    public Optional<CourseCoAttainmentRecord> findCoAttainment(UUID courseId, UUID runId, UUID courseOutcomeId) {
        String sql = """
                SELECT cca.id, cca.calculation_run_id, cca.policy_version_id, cca.course_id,
                       cca.course_outcome_id, cca.academic_year_id, cca.semester_id,
                       co.co_number, co.co_code,
                       COALESCE(co.target_value, cpv.target_student_score_pct) AS target_percent,
                       cca.formative_percent, cca.formative_level, cca.summative_percent, cca.summative_level,
                       cca.direct_value, cca.indirect_percent, cca.indirect_level, cca.final_value,
                       cca.students_counted, cca.students_meeting_target,
                       cca.calculation_trace::text AS calculation_trace_text,
                       cca.created_at, cca.updated_at
                FROM course_co_attainment cca
                JOIN course_outcomes co ON co.id = cca.course_outcome_id
                JOIN calculation_policy_versions cpv ON cpv.id = cca.policy_version_id
                WHERE cca.course_id = :courseId AND cca.calculation_run_id = :runId AND cca.course_outcome_id = :coId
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
        return (rs, rowNum) -> {
            Map<String, Object> trace = readJson(rs.getString("calculation_trace_text"));
            java.math.BigDecimal targetPercent = rs.getBigDecimal("target_percent");
            java.math.BigDecimal formativePercent = rs.getBigDecimal("formative_percent");
            java.math.BigDecimal gapToTarget = extractBigDecimal(trace.get("gapValue"));
            if (gapToTarget == null && targetPercent != null && formativePercent != null) {
                gapToTarget = targetPercent.subtract(formativePercent).max(java.math.BigDecimal.ZERO);
            }
            return new CourseCoAttainmentRecord(
                    rs.getObject("id", UUID.class),
                    rs.getObject("calculation_run_id", UUID.class),
                    rs.getObject("policy_version_id", UUID.class),
                    rs.getObject("course_id", UUID.class),
                    rs.getObject("course_outcome_id", UUID.class),
                    rs.getObject("academic_year_id", UUID.class),
                    rs.getObject("semester_id", UUID.class),
                    rs.getInt("co_number"),
                    rs.getString("co_code"),
                    targetPercent,
                    formativePercent,
                    rs.getBigDecimal("formative_level"),
                    rs.getBigDecimal("summative_percent"),
                    rs.getBigDecimal("summative_level"),
                    rs.getBigDecimal("direct_value"),
                    rs.getBigDecimal("indirect_percent"),
                    rs.getBigDecimal("indirect_level"),
                    rs.getBigDecimal("final_value"),
                    rs.getInt("students_counted"),
                    rs.getInt("students_meeting_target"),
                    gapToTarget,
                    trace,
                    toInstant(rs, "created_at"),
                    toInstant(rs, "updated_at"));
        };
    }

    private java.math.BigDecimal extractBigDecimal(Object val) {
        if (val instanceof java.math.BigDecimal bd) {
            return bd;
        }
        if (val instanceof Number n) {
            return new java.math.BigDecimal(n.toString());
        }
        if (val instanceof String s && !s.isBlank()) {
            try {
                return new java.math.BigDecimal(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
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

    @Override
    public void insertStudentCieResults(List<StudentCieResultRecord> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO student_cie_results (
                    id, calculation_run_id, policy_version_id, scheme_id, student_id, course_id,
                    academic_year_id, semester_id, course_type, total_cie_marks, max_cie_marks,
                    meets_minimums, component_breakdown, calculated_at, created_at, updated_at
                ) VALUES (
                    :id, :runId, :policyId, :schemeId, :studentId, :courseId,
                    :yearId, :semId, :courseType, :totalMarks, :maxMarks,
                    :meetsMinimums, CAST(:breakdown AS jsonb), :calculatedAt, :createdAt, :updatedAt
                )
                """;
        for (StudentCieResultRecord r : rows) {
            jdbc.update(sql, new MapSqlParameterSource()
                    .addValue("id", r.id())
                    .addValue("runId", r.calculationRunId())
                    .addValue("policyId", r.policyVersionId())
                    .addValue("schemeId", r.schemeId(), java.sql.Types.OTHER)
                    .addValue("studentId", r.studentId())
                    .addValue("courseId", r.courseId())
                    .addValue("yearId", r.academicYearId())
                    .addValue("semId", r.semesterId())
                    .addValue("courseType", r.courseType())
                    .addValue("totalMarks", r.totalCieMarks())
                    .addValue("maxMarks", r.maxCieMarks())
                    .addValue("meetsMinimums", r.meetsMinimums())
                    .addValue("breakdown", writeJson(r.componentBreakdown()))
                    .addValue("calculatedAt", Timestamp.from(r.calculatedAt()))
                    .addValue("createdAt", Timestamp.from(r.createdAt()))
                    .addValue("updatedAt", Timestamp.from(r.updatedAt())));
        }
    }

    @Override
    public List<StudentCieResultRecord> findStudentCieResultsByRun(UUID courseId, UUID runId) {
        return jdbc.query("""
                SELECT * FROM student_cie_results
                WHERE course_id = :courseId AND calculation_run_id = :runId
                ORDER BY student_id
                """,
                new MapSqlParameterSource("courseId", courseId).addValue("runId", runId),
                (rs, rowNum) -> new StudentCieResultRecord(
                        rs.getObject("id", UUID.class),
                        rs.getObject("calculation_run_id", UUID.class),
                        rs.getObject("policy_version_id", UUID.class),
                        rs.getObject("scheme_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("course_id", UUID.class),
                        rs.getObject("academic_year_id", UUID.class),
                        rs.getObject("semester_id", UUID.class),
                        rs.getString("course_type"),
                        rs.getBigDecimal("total_cie_marks"),
                        rs.getBigDecimal("max_cie_marks"),
                        rs.getBoolean("meets_minimums"),
                        readJson(rs.getString("component_breakdown")),
                        toInstant(rs, "calculated_at"),
                        toInstant(rs, "created_at"),
                        toInstant(rs, "updated_at")));
    }

    @Override
    public void insertPoPsoResults(List<PoPsoResultRecord> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO po_pso_results (
                    id, calculation_run_id, policy_version_id, course_id, academic_year_id, semester_id,
                    program_outcome_id, program_specific_outcome_id, basis,
                    weighted_sum, max_weight, percentage, grade,
                    calculation_trace, calculated_at, created_at, updated_at
                ) VALUES (
                    :id, :runId, :policyId, :courseId, :yearId, :semId,
                    :poId, :psoId, :basis,
                    :weightedSum, :maxWeight, :percentage, :grade,
                    CAST(:trace AS jsonb), :calculatedAt, :createdAt, :updatedAt
                )
                """;
        for (PoPsoResultRecord r : rows) {
            jdbc.update(sql, new MapSqlParameterSource()
                    .addValue("id", r.id())
                    .addValue("runId", r.calculationRunId())
                    .addValue("policyId", r.policyVersionId())
                    .addValue("courseId", r.courseId())
                    .addValue("yearId", r.academicYearId())
                    .addValue("semId", r.semesterId())
                    .addValue("poId", r.programOutcomeId(), java.sql.Types.OTHER)
                    .addValue("psoId", r.programSpecificOutcomeId(), java.sql.Types.OTHER)
                    .addValue("basis", r.basis())
                    .addValue("weightedSum", r.weightedSum())
                    .addValue("maxWeight", r.maxWeight())
                    .addValue("percentage", r.percentage())
                    .addValue("grade", r.grade())
                    .addValue("trace", writeJson(r.calculationTrace()))
                    .addValue("calculatedAt", Timestamp.from(r.calculatedAt()))
                    .addValue("createdAt", Timestamp.from(r.createdAt()))
                    .addValue("updatedAt", Timestamp.from(r.updatedAt())));
        }
    }

    @Override
    public List<PoPsoResultRecord> findPoPsoResultsByRun(UUID courseId, UUID runId) {
        return jdbc.query("""
                SELECT r.*,
                       COALESCE(po.code, pso.code) AS target_code
                FROM po_pso_results r
                LEFT JOIN program_outcomes po ON po.id = r.program_outcome_id
                LEFT JOIN program_specific_outcomes pso ON pso.id = r.program_specific_outcome_id
                WHERE r.course_id = :courseId AND r.calculation_run_id = :runId
                ORDER BY r.basis, COALESCE(po.code, pso.code)
                """,
                new MapSqlParameterSource("courseId", courseId).addValue("runId", runId),
                (rs, rowNum) -> new PoPsoResultRecord(
                        rs.getObject("id", UUID.class),
                        rs.getObject("calculation_run_id", UUID.class),
                        rs.getObject("policy_version_id", UUID.class),
                        rs.getObject("course_id", UUID.class),
                        rs.getObject("academic_year_id", UUID.class),
                        rs.getObject("semester_id", UUID.class),
                        rs.getObject("program_outcome_id", UUID.class),
                        rs.getObject("program_specific_outcome_id", UUID.class),
                        rs.getString("target_code"),
                        rs.getString("basis"),
                        rs.getBigDecimal("weighted_sum"),
                        rs.getBigDecimal("max_weight"),
                        rs.getBigDecimal("percentage"),
                        rs.getBigDecimal("grade"),
                        readJson(rs.getString("calculation_trace")),
                        toInstant(rs, "calculated_at"),
                        toInstant(rs, "created_at"),
                        toInstant(rs, "updated_at")));
    }
}
