package com.cie.attainment.calculation;

import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.AttendanceInput;
import com.cie.attainment.calculation.engine.CalculationInput.ChoiceGroupInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.SelectionRuleType;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.course.CourseOutcomeRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCalculationInputLoader implements CalculationInputLoader {

    private final NamedParameterJdbcTemplate jdbc;
    private final CourseOutcomeRepository courseOutcomes;

    public JdbcCalculationInputLoader(NamedParameterJdbcTemplate jdbc, CourseOutcomeRepository courseOutcomes) {
        this.jdbc = jdbc;
        this.courseOutcomes = courseOutcomes;
    }

    @Override
    public CalculationInput load(UUID courseId, UUID institutionId) {
        CourseContext ctx = loadContext(courseId).orElse(null);
        UUID academicYearId = ctx == null ? null : ctx.academicYearId();
        UUID semesterId = ctx == null ? null : ctx.semesterId();

        List<CourseOutcomeInput> cos = courseOutcomes.findAllByCourse(institutionId, courseId).stream()
                .map(co -> new CourseOutcomeInput(co.id(), co.coNumber(), co.coCode(), co.targetValue()))
                .toList();
        List<StudentInput> students = loadStudents(courseId, academicYearId, semesterId);
        List<AssessmentInput> assessments = loadAssessments(courseId, academicYearId, semesterId);
        List<StudentMarkInput> marks = loadMarks(courseId);
        List<AttendanceInput> attendance = loadAttendance(courseId, academicYearId, semesterId);

        return new CalculationInput(courseId, cos, students, assessments, marks, attendance, null);
    }

    private java.util.Optional<CourseContext> loadContext(UUID courseId) {
        String sql = """
                SELECT c.id AS course_id, c.department_id, d.institution_id,
                       (SELECT ay.id FROM academic_years ay WHERE ay.institution_id = d.institution_id AND ay.is_current = true ORDER BY ay.start_date DESC LIMIT 1) AS academic_year_id,
                       (SELECT s.id FROM semesters s JOIN academic_years ay2 ON ay2.id = s.academic_year_id
                         WHERE ay2.institution_id = d.institution_id AND s.is_current = true ORDER BY s.start_date DESC LIMIT 1) AS semester_id
                FROM courses c JOIN departments d ON d.id = c.department_id
                WHERE c.id = :courseId
                """;
        List<CourseContext> rows = jdbc.query(sql, new MapSqlParameterSource("courseId", courseId), (rs, n) ->
                new CourseContext(rs.getObject("course_id", UUID.class), rs.getObject("department_id", UUID.class),
                        rs.getObject("institution_id", UUID.class), rs.getObject("academic_year_id", UUID.class),
                        rs.getObject("semester_id", UUID.class)));
        return rows.stream().findFirst();
    }

    @Override
    public List<StudentInput> loadStudents(UUID courseId, UUID academicYearId, UUID semesterId) {
        if (academicYearId == null || semesterId == null) {
            return List.of();
        }
        String sql = """
                SELECT e.student_id, s.usn, s.full_name
                FROM enrollments e
                JOIN students s ON s.id = e.student_id
                WHERE e.course_id = :courseId AND e.academic_year_id = :academicYearId AND e.semester_id = :semesterId
                  AND e.status = 'ACTIVE'
                ORDER BY s.usn, e.student_id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId),
                (rs, n) -> new StudentInput(rs.getObject("student_id", UUID.class), rs.getString("usn"), rs.getString("full_name")));
    }

    private List<AssessmentInput> loadAssessments(UUID courseId, UUID academicYearId, UUID semesterId) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, name, assessment_type, assessment_category, max_marks
                FROM assessments
                WHERE course_id = :courseId AND is_published = true
                """);
        MapSqlParameterSource params = new MapSqlParameterSource("courseId", courseId);
        if (academicYearId != null) {
            sql.append(" AND academic_year_id = :academicYearId");
            params.addValue("academicYearId", academicYearId);
        }
        if (semesterId != null) {
            sql.append(" AND semester_id = :semesterId");
            params.addValue("semesterId", semesterId);
        }
        sql.append(" ORDER BY created_at, id");
        List<AssessmentRow> rows = jdbc.query(sql.toString(), params, (rs, n) -> new AssessmentRow(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("assessment_type"),
                rs.getString("assessment_category"),
                rs.getBigDecimal("max_marks")));

        List<AssessmentInput> result = new ArrayList<>();
        for (AssessmentRow a : rows) {
            List<ChoiceGroupInput> groups = loadChoiceGroups(a.id());
            List<QuestionInput> questions = loadQuestions(a.id());
            result.add(new AssessmentInput(
                    a.id(), a.name(), a.assessmentType(), mapCategory(a.assessmentCategory()), a.maxMarks(),
                    groups, questions));
        }
        return result;
    }

    private List<ChoiceGroupInput> loadChoiceGroups(UUID assessmentId) {
        String sql = """
                SELECT id, group_name, selection_rule, pick_count, display_order
                FROM question_choice_groups
                WHERE assessment_id = :assessmentId
                ORDER BY display_order, id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("assessmentId", assessmentId), (rs, n) ->
                new ChoiceGroupInput(
                        rs.getObject("id", UUID.class),
                        rs.getInt("display_order"),
                        rs.getString("group_name"),
                        mapSelectionRule(rs.getString("selection_rule")),
                        (Integer) rs.getObject("pick_count"),
                        null));
    }

    private List<QuestionInput> loadQuestions(UUID assessmentId) {
        String sql = """
                SELECT id, question_label, question_number, max_marks, choice_group_id, option_key, is_exempt_from_mapping
                FROM assessment_questions
                WHERE assessment_id = :assessmentId
                ORDER BY question_number, id
                """;
        List<QuestionRow> qRows = jdbc.query(sql, new MapSqlParameterSource("assessmentId", assessmentId), (rs, n) -> new QuestionRow(
                rs.getObject("id", UUID.class),
                rs.getString("question_label"),
                rs.getInt("question_number"),
                rs.getBigDecimal("max_marks"),
                rs.getObject("choice_group_id", UUID.class),
                rs.getString("option_key"),
                rs.getBoolean("is_exempt_from_mapping")));

        Map<UUID, List<QuestionCoMappingInput>> mappings = loadMappingsForAssessment(assessmentId);
        List<QuestionInput> result = new ArrayList<>();
        for (QuestionRow q : qRows) {
            result.add(new QuestionInput(
                    q.id(), q.choiceGroupId(), q.optionKey(), q.questionNumber(), q.label(), q.maxMarks(),
                    mappings.getOrDefault(q.id(), List.of()), q.exempt()));
        }
        return result;
    }

    private Map<UUID, List<QuestionCoMappingInput>> loadMappingsForAssessment(UUID assessmentId) {
        String sql = """
                SELECT qcm.id, qcm.question_id, qcm.course_outcome_id, qcm.weight
                FROM question_co_mapping qcm
                JOIN assessment_questions aq ON aq.id = qcm.question_id
                WHERE aq.assessment_id = :assessmentId AND qcm.superseded_at IS NULL
                """;
        List<Map<String, Object>> rows = jdbc.queryForList(sql, new MapSqlParameterSource("assessmentId", assessmentId));
        Map<UUID, List<QuestionCoMappingInput>> map = new HashMap<>();
        for (Map<String, Object> r : rows) {
            UUID mappingId = (UUID) r.get("id");
            UUID qid = (UUID) r.get("question_id");
            UUID coId = (UUID) r.get("course_outcome_id");
            java.math.BigDecimal weight = (java.math.BigDecimal) r.get("weight");
            map.computeIfAbsent(qid, k -> new ArrayList<>()).add(new QuestionCoMappingInput(mappingId, coId, weight));
        }
        return map;
    }

    private List<StudentMarkInput> loadMarks(UUID courseId) {
        String sql = """
                SELECT sm.student_id, sm.assessment_id, sm.question_id, sm.marks_obtained, sm.status
                FROM student_marks sm
                JOIN assessment_questions aq ON aq.id = sm.question_id
                JOIN assessments a ON a.id = sm.assessment_id
                WHERE a.course_id = :courseId
                """;
        return jdbc.query(sql, new MapSqlParameterSource("courseId", courseId), (rs, n) -> new StudentMarkInput(
                rs.getObject("student_id", UUID.class),
                rs.getObject("assessment_id", UUID.class),
                rs.getObject("question_id", UUID.class),
                mapMarkStatus(rs.getString("status")),
                rs.getBigDecimal("marks_obtained")));
    }

    private List<AttendanceInput> loadAttendance(UUID courseId, UUID academicYearId, UUID semesterId) {
        if (academicYearId == null || semesterId == null) {
            return List.of();
        }
        // No per-assessment attendance in schema; attach to a synthetic/null assessment context is not supported.
        // We load course-level attendance as a single record per student with assessmentId = courseId surrogate not possible.
        // Therefore return empty and let calculation treat attendance as unavailable unless modeled as assessment.
        // (Fail-closed is preserved because no attendance-derived assessment exists.)
        String sql = """
                SELECT student_id, classes_attended, classes_conducted
                FROM attendance
                WHERE course_id = :courseId AND academic_year_id = :academicYearId AND semester_id = :semesterId
                """;
        // AttendanceInput requires assessmentId; schema stores course-level attendance (not assessment-linked).
        // Return empty to avoid inventing IDs; attendance calculator will see no rows.
        jdbc.query(sql, new MapSqlParameterSource("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId), (rs, n) -> 1);
        return List.of();
    }

    private AssessmentCategoryType mapCategory(String value) {
        if (value == null) return AssessmentCategoryType.FORMATIVE;
        return switch (value.toUpperCase()) {
            case "SUMMATIVE" -> AssessmentCategoryType.SUMMATIVE;
            default -> AssessmentCategoryType.FORMATIVE;
        };
    }

    private SelectionRuleType mapSelectionRule(String value) {
        if (value == null) return SelectionRuleType.ALL;
        return switch (value.toUpperCase()) {
            case "BEST_OF" -> SelectionRuleType.BEST_OF;
            case "MANDATORY" -> SelectionRuleType.MANDATORY;
            case "CUSTOM" -> SelectionRuleType.CUSTOM;
            default -> SelectionRuleType.ALL;
        };
    }

    private MarkStatusType mapMarkStatus(String value) {
        if (value == null) return MarkStatusType.NOT_ENTERED;
        return switch (value.toUpperCase()) {
            case "PRESENT", "ENTERED" -> MarkStatusType.ENTERED;
            case "ABSENT" -> MarkStatusType.ABSENT;
            case "WITHHELD" -> MarkStatusType.WITHHELD;
            case "EXEMPT" -> MarkStatusType.EXEMPT;
            default -> MarkStatusType.NOT_ENTERED;
        };
    }

    private record AssessmentRow(UUID id, String name, String assessmentType, String assessmentCategory,
                                 java.math.BigDecimal maxMarks) { }
    private record QuestionRow(UUID id, String label, int questionNumber, java.math.BigDecimal maxMarks,
                               UUID choiceGroupId, String optionKey, boolean exempt) { }
}
