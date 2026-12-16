package com.cie.attainment.calculation;

import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.AttendanceInput;
import com.cie.attainment.calculation.engine.CalculationInput.ChoiceGroupInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.PoPsoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.PoPsoTargetType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.SelectionRuleType;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyCoLink;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyQuestionInput;
import com.cie.attainment.calculation.engine.CieSchemeInput;
import com.cie.attainment.configuration.CourseAssessmentSchemeRepository;
import com.cie.attainment.course.CoPoMapping;
import com.cie.attainment.course.CoPoMappingRepository;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.survey.SurveyQuestion;
import com.cie.attainment.survey.SurveyQuestionType;
import com.cie.attainment.survey.SurveyRepository;
import com.cie.attainment.survey.SurveyStatus;
import com.cie.attainment.survey.SurveyTemplate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
    private final CourseAssessmentSchemeRepository schemes;
    private final CoPoMappingRepository coPoMappings;
    private final SurveyRepository surveys;

    public JdbcCalculationInputLoader(
            NamedParameterJdbcTemplate jdbc,
            CourseOutcomeRepository courseOutcomes,
            CourseAssessmentSchemeRepository schemes,
            CoPoMappingRepository coPoMappings,
            SurveyRepository surveys) {
        this.jdbc = jdbc;
        this.courseOutcomes = courseOutcomes;
        this.schemes = schemes;
        this.coPoMappings = coPoMappings;
        this.surveys = surveys;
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
        SurveyInput survey = loadSurvey(institutionId, courseId);
        CieSchemeInput cieScheme = loadCieScheme(institutionId, courseId);
        List<PoPsoMappingInput> poPsoMappings = loadPoPsoMappings(institutionId, courseId);

        return new CalculationInput(
                courseId, cos, students, assessments, marks, attendance, survey, cieScheme, poPsoMappings);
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
                  AND e.deleted_at IS NULL
                  AND s.deleted_at IS NULL
                ORDER BY s.usn, e.student_id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId),
                (rs, n) -> new StudentInput(rs.getObject("student_id", UUID.class), rs.getString("usn"), rs.getString("full_name")));
    }

    private List<AssessmentInput> loadAssessments(UUID courseId, UUID academicYearId, UUID semesterId) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, assessment_name, assessment_type, component_label, assessment_category, max_marks
                FROM assessments
                WHERE course_id = :courseId
                  AND status IN ('PUBLISHED', 'LOCKED')
                  AND deleted_at IS NULL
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
                rs.getString("assessment_name"),
                rs.getString("assessment_type"),
                rs.getString("component_label"),
                rs.getString("assessment_category"),
                rs.getBigDecimal("max_marks")));

        List<AssessmentInput> result = new ArrayList<>();
        for (AssessmentRow a : rows) {
            List<ChoiceGroupInput> groups = loadChoiceGroups(a.id());
            List<QuestionInput> questions = loadQuestions(a.id());
            result.add(new AssessmentInput(
                    a.id(), a.name(), a.assessmentType(), a.componentLabel(),
                    mapCategory(a.assessmentCategory()), a.maxMarks(), groups, questions));
        }
        return result;
    }

    private List<ChoiceGroupInput> loadChoiceGroups(UUID assessmentId) {
        String sql = """
                SELECT id, group_name, selection_rule, pick_count, group_no
                FROM question_choice_groups
                WHERE assessment_id = :assessmentId AND deleted_at IS NULL
                ORDER BY group_no, id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("assessmentId", assessmentId), (rs, n) ->
                new ChoiceGroupInput(
                        rs.getObject("id", UUID.class),
                        rs.getInt("group_no"),
                        rs.getString("group_name"),
                        mapSelectionRule(rs.getString("selection_rule")),
                        (Integer) rs.getObject("pick_count"),
                        null));
    }

    private List<QuestionInput> loadQuestions(UUID assessmentId) {
        String sql = """
                SELECT id, question_label, sequence_no, max_marks, choice_group_id, option_key
                FROM assessment_questions
                WHERE assessment_id = :assessmentId AND deleted_at IS NULL
                ORDER BY sequence_no, id
                """;
        List<QuestionRow> qRows = jdbc.query(sql, new MapSqlParameterSource("assessmentId", assessmentId), (rs, n) -> new QuestionRow(
                rs.getObject("id", UUID.class),
                rs.getString("question_label"),
                rs.getInt("sequence_no"),
                rs.getBigDecimal("max_marks"),
                rs.getObject("choice_group_id", UUID.class),
                rs.getString("option_key"),
                false));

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
                SELECT qcm.id, qcm.question_id, qcm.course_outcome_id, qcm.mapping_weight
                FROM question_co_mapping qcm
                JOIN assessment_questions aq ON aq.id = qcm.question_id
                WHERE aq.assessment_id = :assessmentId
                  AND aq.deleted_at IS NULL
                  AND qcm.superseded_at IS NULL
                """;
        List<Map<String, Object>> rows = jdbc.queryForList(sql, new MapSqlParameterSource("assessmentId", assessmentId));
        Map<UUID, List<QuestionCoMappingInput>> map = new HashMap<>();
        for (Map<String, Object> r : rows) {
            UUID mappingId = (UUID) r.get("id");
            UUID qid = (UUID) r.get("question_id");
            UUID coId = (UUID) r.get("course_outcome_id");
            java.math.BigDecimal weight = (java.math.BigDecimal) r.get("mapping_weight");
            map.computeIfAbsent(qid, k -> new ArrayList<>()).add(new QuestionCoMappingInput(mappingId, coId, weight));
        }
        return map;
    }

    private List<StudentMarkInput> loadMarks(UUID courseId) {
        String sql = """
                SELECT sm.student_id, sm.assessment_id, sm.question_id, sm.obtained_marks, sm.mark_status
                FROM student_marks sm
                JOIN assessment_questions aq ON aq.id = sm.question_id
                JOIN assessments a ON a.id = sm.assessment_id
                WHERE a.course_id = :courseId
                  AND a.deleted_at IS NULL
                  AND aq.deleted_at IS NULL
                  AND sm.deleted_at IS NULL
                """;
        return jdbc.query(sql, new MapSqlParameterSource("courseId", courseId), (rs, n) -> new StudentMarkInput(
                rs.getObject("student_id", UUID.class),
                rs.getObject("assessment_id", UUID.class),
                rs.getObject("question_id", UUID.class),
                mapMarkStatus(rs.getString("mark_status")),
                rs.getBigDecimal("obtained_marks")));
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

    private record AssessmentRow(UUID id, String name, String assessmentType, String componentLabel,
                                 String assessmentCategory, java.math.BigDecimal maxMarks) { }
    private record QuestionRow(UUID id, String label, int questionNumber, java.math.BigDecimal maxMarks,
                               UUID choiceGroupId, String optionKey, boolean exempt) { }

    private CieSchemeInput loadCieScheme(UUID institutionId, UUID courseId) {
        List<String> types = jdbc.queryForList(
                "SELECT course_type FROM courses WHERE id = :courseId AND deleted_at IS NULL",
                new MapSqlParameterSource("courseId", courseId),
                String.class);
        if (types.isEmpty() || types.get(0) == null || types.get(0).isBlank()) {
            return null;
        }
        return schemes.resolveForCourse(institutionId, courseId, types.get(0))
                .map(CalculationPolicyMapper::toEngineScheme)
                .orElse(null);
    }

    private List<PoPsoMappingInput> loadPoPsoMappings(UUID institutionId, UUID courseId) {
        List<CoPoMapping> active = coPoMappings.findActiveByCourse(institutionId, courseId);
        List<PoPsoMappingInput> result = new ArrayList<>();
        for (CoPoMapping m : active) {
            if (m.programOutcomeId() != null) {
                result.add(new PoPsoMappingInput(
                        m.id(), m.courseOutcomeId(), PoPsoTargetType.PO,
                        m.programOutcomeId(), m.poCode(), m.strength()));
            } else if (m.programSpecificOutcomeId() != null) {
                result.add(new PoPsoMappingInput(
                        m.id(), m.courseOutcomeId(), PoPsoTargetType.PSO,
                        m.programSpecificOutcomeId(), m.psoCode(), m.strength()));
            }
        }
        return result;
    }

    private SurveyInput loadSurvey(UUID institutionId, UUID courseId) {
        List<SurveyTemplate> courseSurveys = surveys.findCourseSurveys(institutionId, courseId);
        SurveyTemplate closed = courseSurveys.stream()
                .filter(t -> t.status() == SurveyStatus.CLOSED)
                .max(Comparator.comparing(SurveyTemplate::updatedAt))
                .orElse(null);
        if (closed == null) {
            return null;
        }
        long respondentCount = surveys.countRespondents(closed.id());
        Map<UUID, Map<Integer, Long>> distribution = surveys.countRatingDistribution(closed.id());
        List<SurveyQuestion> questions = surveys.findQuestions(closed.id());

        List<SurveyQuestionInput> qInputs = new ArrayList<>();
        for (SurveyQuestion q : questions) {
            if (q.questionType() != SurveyQuestionType.RATING) {
                continue;
            }
            Map<Integer, Long> rawCounts = distribution.getOrDefault(q.id(), Map.of());
            Map<Integer, Integer> intCounts = new LinkedHashMap<>();
            rawCounts.forEach((k, v) -> intCounts.put(k, v == null ? 0 : Math.toIntExact(v)));

            List<SurveyCoLink> coLinks = q.courseOutcomeId() == null
                    ? List.of()
                    : List.of(new SurveyCoLink(q.courseOutcomeId(), BigDecimal.ONE));
            qInputs.add(new SurveyQuestionInput(
                    q.id(),
                    q.sequenceNo(),
                    "Q" + q.sequenceNo(),
                    q.countedRatingValues(),
                    q.includeInAttainment(),
                    coLinks,
                    intCounts));
        }
        return new SurveyInput(closed.id(), true, Math.toIntExact(respondentCount), qInputs);
    }
}
