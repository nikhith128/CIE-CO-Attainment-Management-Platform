package com.cie.attainment.calculation.engine;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable academic input snapshot for a course calculation run.
 *
 * <p>Students are keyed strictly by {@code studentId} (and normalized {@code usn}), never by row
 * index or display name.</p>
 */
public record CalculationInput(
        UUID courseId,
        List<CourseOutcomeInput> courseOutcomes,
        List<StudentInput> students,
        List<AssessmentInput> assessments,
        List<StudentMarkInput> marks,
        List<AttendanceInput> attendance,
        SurveyInput survey,
        CieSchemeInput cieScheme,
        List<PoPsoMappingInput> poPsoMappings) {

    public CalculationInput {
        Objects.requireNonNull(courseId, "courseId is required");
        courseOutcomes = courseOutcomes == null ? List.of() : List.copyOf(courseOutcomes);
        students = students == null ? List.of() : List.copyOf(students);
        assessments = assessments == null ? List.of() : List.copyOf(assessments);
        marks = marks == null ? List.of() : List.copyOf(marks);
        attendance = attendance == null ? List.of() : List.copyOf(attendance);
        poPsoMappings = poPsoMappings == null ? List.of() : List.copyOf(poPsoMappings);
    }

    public CalculationInput(
            UUID courseId,
            List<CourseOutcomeInput> courseOutcomes,
            List<StudentInput> students,
            List<AssessmentInput> assessments,
            List<StudentMarkInput> marks,
            List<AttendanceInput> attendance,
            SurveyInput survey) {
        this(courseId, courseOutcomes, students, assessments, marks, attendance, survey, null, List.of());
    }

    public record CourseOutcomeInput(
            UUID id,
            int coNumber,
            String coCode,
            BigDecimal targetValueOverride) {
    }

    public record StudentInput(
            UUID studentId,
            String usn,
            String fullName) {
    }

    public enum AssessmentCategoryType {
        FORMATIVE,
        SUMMATIVE
    }

    public enum SelectionRuleType {
        BEST_OF,
        MANDATORY,
        ALL,
        CUSTOM
    }

    public enum MarkStatusType {
        NOT_ENTERED,
        ENTERED,
        ABSENT,
        WITHHELD,
        EXEMPT
    }

    public record AssessmentInput(
            UUID assessmentId,
            String assessmentName,
            String assessmentType,
            String componentLabel,
            AssessmentCategoryType assessmentCategory,
            BigDecimal maxMarks,
            List<ChoiceGroupInput> choiceGroups,
            List<QuestionInput> questions) {

        public AssessmentInput {
            choiceGroups = choiceGroups == null ? List.of() : List.copyOf(choiceGroups);
            questions = questions == null ? List.of() : List.copyOf(questions);
        }

        public AssessmentInput(
                UUID assessmentId,
                String assessmentName,
                String assessmentType,
                AssessmentCategoryType assessmentCategory,
                BigDecimal maxMarks,
                List<ChoiceGroupInput> choiceGroups,
                List<QuestionInput> questions) {
            this(assessmentId, assessmentName, assessmentType, null, assessmentCategory, maxMarks, choiceGroups, questions);
        }
    }

    public record ChoiceGroupInput(
            UUID choiceGroupId,
            int groupNo,
            String groupName,
            SelectionRuleType selectionRule,
            Integer pickCount,
            Integer customTopN) {
    }

    public record QuestionInput(
            UUID questionId,
            UUID choiceGroupId,
            String optionKey,
            int sequenceNo,
            String questionLabel,
            BigDecimal maxMarks,
            List<QuestionCoMappingInput> coMappings,
            boolean coMappingExempt) {

        public QuestionInput {
            coMappings = coMappings == null ? List.of() : List.copyOf(coMappings);
        }
    }

    public record QuestionCoMappingInput(
            UUID mappingId,
            UUID courseOutcomeId,
            BigDecimal mappingWeight) {
    }

    public record StudentMarkInput(
            UUID studentId,
            UUID assessmentId,
            UUID questionId,
            MarkStatusType markStatus,
            BigDecimal obtainedMarks) {
    }

    public record AttendanceInput(
            UUID studentId,
            UUID assessmentId,
            int attendedClasses,
            int conductedClasses) {
    }

    public record SurveyInput(
            UUID surveyId,
            boolean closed,
            int respondentCount,
            List<SurveyQuestionInput> questions) {

        public SurveyInput {
            questions = questions == null ? List.of() : List.copyOf(questions);
        }
    }

    public record SurveyQuestionInput(
            UUID questionId,
            int sequenceNo,
            String questionCode,
            List<Integer> countedRatingValues,
            boolean includeInAttainment,
            List<SurveyCoLink> mappedCos,
            Map<Integer, Integer> ratingCounts) {

        public SurveyQuestionInput {
            countedRatingValues = countedRatingValues == null
                    ? List.of()
                    : List.copyOf(countedRatingValues);
            mappedCos = mappedCos == null ? List.of() : List.copyOf(mappedCos);
            ratingCounts = ratingCounts == null ? Map.of() : Map.copyOf(ratingCounts);
        }
    }

    public record SurveyCoLink(
            UUID courseOutcomeId,
            BigDecimal weight) {
    }

    public enum PoPsoTargetType {
        PO,
        PSO
    }

    public record PoPsoMappingInput(
            UUID mappingId,
            UUID courseOutcomeId,
            PoPsoTargetType targetType,
            UUID targetId,
            String targetCode,
            int strength) {
    }
}
