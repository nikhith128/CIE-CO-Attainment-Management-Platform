package com.cie.attainment.calculation.engine;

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
import com.cie.attainment.calculation.engine.CalculationInput.SurveyInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyQuestionInput;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Fail-closed validator for calculation policies and course inputs.
 */
public final class CalculationValidator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private CalculationValidator() {
    }

    public static void validate(CalculationInput input, CalculationPolicy policy) {
        if (input == null) {
            throw new CalculationException(CalculationErrorCode.CALCULATION_FAILED, "CalculationInput is required.");
        }
        if (policy == null) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID, "CalculationPolicy is required.");
        }

        validatePolicy(policy);

        Set<UUID> coIds = validateCourseOutcomes(input);
        Set<UUID> studentIds = validateStudents(input);
        Map<UUID, AssessmentIndex> assessments = validateAssessments(input, policy, coIds);
        validateMarks(input, studentIds, assessments);
        validateAttendance(input, studentIds);
        validateSurvey(input.survey(), policy, coIds);
    }

    public static void validatePolicy(CalculationPolicy policy) {
        if (policy.roundingMode() != RoundingMode.UP) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "roundingMode",
                    "Only RoundingMode.UP (Excel ROUNDUP) is permitted by policy.");
        }
        if (policy.scale() < 0 || policy.scale() > 6) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "scale",
                    "Rounding scale must be between 0 and 6.");
        }
        validatePercentage(policy.at1(), "at1");
        validatePercentage(policy.at2(), "at2");
        validatePercentage(policy.at3(), "at3");
        validatePercentage(policy.at4(), "at4");
        validatePercentage(policy.targetStudentScorePct(), "targetStudentScorePct");
        validatePercentage(policy.ax1(), "ax1");
        validatePercentage(policy.ax2(), "ax2");
        validatePercentage(policy.ax3(), "ax3");

        if (policy.at1().add(policy.at2()).compareTo(HUNDRED) != 0) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "at1",
                    "Formative and summative weights (AT1 + AT2) must sum to 100.");
        }
        if (policy.at3().add(policy.at4()).compareTo(HUNDRED) != 0) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "at3",
                    "Direct and indirect weights (AT3 + AT4) must sum to 100.");
        }
        if (policy.ax1().compareTo(policy.ax2()) >= 0 || policy.ax2().compareTo(policy.ax3()) >= 0) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "ax1",
                    "Level thresholds must satisfy AX1 < AX2 < AX3.");
        }
    }

    private static void validatePercentage(BigDecimal value, String field) {
        if (value == null || value.compareTo(ZERO) < 0 || value.compareTo(HUNDRED) > 0) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    field,
                    field + " must be between 0 and 100.");
        }
    }

    private static Set<UUID> validateCourseOutcomes(CalculationInput input) {
        Set<UUID> coIds = new HashSet<>();
        Set<Integer> coNumbers = new HashSet<>();
        for (CourseOutcomeInput co : input.courseOutcomes()) {
            if (co == null || co.id() == null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED, "Course outcome id is required.");
            }
            if (!coIds.add(co.id())) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED, "Duplicate course outcome id: " + co.id());
            }
            if (!coNumbers.add(co.coNumber())) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Duplicate course outcome number: " + co.coNumber());
            }
            if (co.targetValueOverride() != null
                    && (co.targetValueOverride().compareTo(ZERO) < 0
                            || co.targetValueOverride().compareTo(HUNDRED) > 0)) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_POLICY_INVALID,
                        "targetValueOverride",
                        "Course outcome target override must be between 0 and 100.");
            }
        }
        return coIds;
    }

    private static Set<UUID> validateStudents(CalculationInput input) {
        Set<UUID> studentIds = new HashSet<>();
        for (StudentInput student : input.students()) {
            if (student == null || student.studentId() == null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED, "Student id is required.");
            }
            if (!studentIds.add(student.studentId())) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Duplicate student id in calculation input: " + student.studentId());
            }
        }
        return studentIds;
    }

    private static Map<UUID, AssessmentIndex> validateAssessments(
            CalculationInput input, CalculationPolicy policy, Set<UUID> coIds) {

        Map<UUID, AssessmentIndex> index = new HashMap<>();
        boolean hasSummative = false;

        for (AssessmentInput assessment : input.assessments()) {
            if (assessment == null || assessment.assessmentId() == null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED, "Assessment id is required.");
            }
            if (assessment.assessmentCategory() == null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED, "Assessment category is required.");
            }
            if (assessment.maxMarks() == null || assessment.maxMarks().compareTo(ZERO) <= 0) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Assessment maxMarks must be positive.");
            }

            if (assessment.assessmentCategory() == AssessmentCategoryType.SUMMATIVE) {
                hasSummative = true;
            }

            boolean includedFormative = isIncludedFormativeAssessment(assessment, policy);

            Set<UUID> groupIds = new HashSet<>();
            for (ChoiceGroupInput group : assessment.choiceGroups()) {
                if (group == null || group.choiceGroupId() == null || group.selectionRule() == null) {
                    throw new CalculationException(
                            CalculationErrorCode.CHOICE_GROUP_INVALID,
                            "Choice group id and selectionRule are required.");
                }
                if (!groupIds.add(group.choiceGroupId())) {
                    throw new CalculationException(
                            CalculationErrorCode.CHOICE_GROUP_INVALID,
                            "Duplicate choice group id: " + group.choiceGroupId());
                }
                if (group.selectionRule() == SelectionRuleType.BEST_OF
                        && (group.pickCount() == null || group.pickCount() < 1)) {
                    throw new CalculationException(
                            CalculationErrorCode.CHOICE_GROUP_INVALID,
                            "BEST_OF choice group requires pickCount >= 1.");
                }
                if (group.selectionRule() == SelectionRuleType.CUSTOM
                        && (group.customTopN() == null || group.customTopN() < 1)) {
                    throw new CalculationException(
                            CalculationErrorCode.CHOICE_GROUP_INVALID,
                            "CUSTOM choice group requires supported customTopN >= 1.");
                }
            }

            Map<UUID, QuestionInput> questionMap = new HashMap<>();
            for (QuestionInput question : assessment.questions()) {
                if (question == null || question.questionId() == null) {
                    throw new CalculationException(
                            CalculationErrorCode.CALCULATION_FAILED, "Question id is required.");
                }
                if (question.maxMarks() == null || question.maxMarks().compareTo(ZERO) <= 0) {
                    throw new CalculationException(
                            CalculationErrorCode.CALCULATION_FAILED,
                            "Question maxMarks must be positive for question " + question.questionLabel());
                }
                if (question.choiceGroupId() != null) {
                    if (!groupIds.contains(question.choiceGroupId())) {
                        throw new CalculationException(
                                CalculationErrorCode.CHOICE_GROUP_INVALID,
                                "Question choiceGroupId does not belong to assessment.");
                    }
                    if (question.optionKey() == null || question.optionKey().isBlank()) {
                        throw new CalculationException(
                                CalculationErrorCode.CHOICE_GROUP_INVALID,
                                "Grouped question requires optionKey.");
                    }
                }
                if (includedFormative && question.coMappings().isEmpty() && !question.coMappingExempt()) {
                    throw new CalculationException(
                            CalculationErrorCode.MAPPING_INCOMPLETE,
                            "Formative question '" + question.questionLabel()
                                    + "' has no CO mapping and is not marked exempt.");
                }
                for (QuestionCoMappingInput mapping : question.coMappings()) {
                    if (mapping == null || mapping.courseOutcomeId() == null) {
                        throw new CalculationException(
                                CalculationErrorCode.CO_NOT_IN_COURSE,
                                "CO mapping must reference a course outcome.");
                    }
                    if (!coIds.contains(mapping.courseOutcomeId())) {
                        throw new CalculationException(
                                CalculationErrorCode.CO_NOT_IN_COURSE,
                                "CO mapping references outcome outside course: " + mapping.courseOutcomeId());
                    }
                    if (mapping.mappingWeight() == null || mapping.mappingWeight().compareTo(ZERO) <= 0) {
                        throw new CalculationException(
                                CalculationErrorCode.CALCULATION_FAILED,
                                "Question CO mapping weight must be > 0.");
                    }
                }
                if (questionMap.put(question.questionId(), question) != null) {
                    throw new CalculationException(
                            CalculationErrorCode.CALCULATION_FAILED,
                            "Duplicate question id: " + question.questionId());
                }
            }

            if (index.put(assessment.assessmentId(), new AssessmentIndex(assessment, questionMap)) != null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Duplicate assessment id: " + assessment.assessmentId());
            }
        }

        if (hasSummative) {
            if (policy.summativeSource() == null
                    || policy.summativeSource().maxMarks() == null
                    || policy.summativeSource().maxMarks().compareTo(ZERO) <= 0) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_POLICY_INVALID,
                        "summativeSource",
                        "Summative assessments require a valid summativeSource.maxMarks > 0 in policy.");
            }
        }

        return index;
    }

    public static boolean isIncludedFormativeAssessment(
            AssessmentInput assessment, CalculationPolicy policy) {
        if (assessment.assessmentCategory() != AssessmentCategoryType.FORMATIVE) {
            return false;
        }
        if ("ASSIGNMENT".equalsIgnoreCase(assessment.assessmentType())) {
            return policy.includeAssignmentsInCie();
        }
        return true;
    }

    private static void validateMarks(
            CalculationInput input, Set<UUID> studentIds, Map<UUID, AssessmentIndex> assessments) {

        Set<String> seenCells = new HashSet<>();
        for (StudentMarkInput mark : input.marks()) {
            if (mark == null || mark.studentId() == null || mark.assessmentId() == null
                    || mark.questionId() == null || mark.markStatus() == null) {
                throw new CalculationException(
                        CalculationErrorCode.MARKS_INVALID_STATUS,
                        "Mark record requires studentId, assessmentId, questionId, and markStatus.");
            }
            if (!studentIds.contains(mark.studentId())) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Mark references unknown or unenrolled student: " + mark.studentId());
            }
            AssessmentIndex assessmentIndex = assessments.get(mark.assessmentId());
            if (assessmentIndex == null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Mark references unknown assessment: " + mark.assessmentId());
            }
            QuestionInput question = assessmentIndex.questions().get(mark.questionId());
            if (question == null) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Mark question " + mark.questionId() + " does not belong to assessment "
                                + mark.assessmentId());
            }
            String cellKey = mark.studentId() + ":" + mark.assessmentId() + ":" + mark.questionId();
            if (!seenCells.add(cellKey)) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Duplicate mark entry for student/assessment/question: " + cellKey);
            }
            if (mark.markStatus() == MarkStatusType.ENTERED) {
                if (mark.obtainedMarks() == null) {
                    throw new CalculationException(
                            CalculationErrorCode.MARKS_INVALID_STATUS,
                            "ENTERED mark requires non-null obtainedMarks.");
                }
                if (mark.obtainedMarks().compareTo(ZERO) < 0) {
                    throw new CalculationException(
                            CalculationErrorCode.MARKS_NEGATIVE,
                            "Obtained marks cannot be negative.");
                }
                if (mark.obtainedMarks().compareTo(question.maxMarks()) > 0) {
                    throw new CalculationException(
                            CalculationErrorCode.MARKS_EXCEEDS_MAX,
                            "Obtained marks exceed question maximum (" + question.maxMarks() + ").");
                }
            } else if (mark.obtainedMarks() != null) {
                throw new CalculationException(
                        CalculationErrorCode.MARKS_INVALID_STATUS,
                        "Non-ENTERED mark status " + mark.markStatus() + " must have null obtainedMarks.");
            }
        }
    }

    private static void validateAttendance(CalculationInput input, Set<UUID> studentIds) {
        for (AttendanceInput att : input.attendance()) {
            if (att == null || att.studentId() == null) {
                throw new CalculationException(
                        CalculationErrorCode.ATTENDANCE_INVALID_COUNT,
                        "Attendance record requires studentId.");
            }
            if (!studentIds.contains(att.studentId())) {
                throw new CalculationException(
                        CalculationErrorCode.CALCULATION_FAILED,
                        "Attendance references unknown student: " + att.studentId());
            }
            if (att.attendedClasses() < 0 || att.conductedClasses() < 0
                    || att.attendedClasses() > att.conductedClasses()) {
                throw new CalculationException(
                        CalculationErrorCode.ATTENDANCE_INVALID_COUNT,
                        "Attendance must satisfy 0 <= attendedClasses <= conductedClasses.");
            }
        }
    }

    private static void validateSurvey(
            SurveyInput survey, CalculationPolicy policy, Set<UUID> coIds) {
        if (survey == null || !survey.closed()) {
            return;
        }
        if (policy.surveyPolicyConfig() == null || !policy.surveyPolicyConfig().indirectEnabled()) {
            return;
        }
        if (policy.surveyPolicyConfig().q6Rule() == CalculationPolicy.CesQ6RuleType.UNSPECIFIED
                || policy.surveyPolicyConfig().coAggregation()
                        == CalculationPolicy.CesCoAggregationType.UNSPECIFIED) {
            throw new CalculationException(
                    CalculationErrorCode.CALCULATION_POLICY_INVALID,
                    "surveyPolicyConfig",
                    "Indirect survey calculation requires approved Q6 rule and CES->CO aggregation rule.");
        }
        for (SurveyQuestionInput question : survey.questions()) {
            for (CalculationInput.SurveyCoLink link : question.mappedCos()) {
                if (!coIds.contains(link.courseOutcomeId())) {
                    throw new CalculationException(
                            CalculationErrorCode.CO_NOT_IN_COURSE,
                            "Survey question CO mapping references outcome outside course: "
                                    + link.courseOutcomeId());
                }
            }
        }
    }

    private record AssessmentIndex(AssessmentInput assessment, Map<UUID, QuestionInput> questions) {
    }
}
