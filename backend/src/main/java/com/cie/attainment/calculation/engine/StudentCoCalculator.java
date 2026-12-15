package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationResult.StudentCoResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Computes per-student, per-CO earned marks, maximum marks, exact percentage, and policy-rounded
 * percentage ({@code STUDENT_CO_PERCENT_V1}) using {@code BigDecimal} + {@code RoundingMode.UP}.
 */
public final class StudentCoCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int EXACT_SCALE = 8;

    public List<StudentCoResult> calculate(CalculationInput input, CalculationPolicy policy) {
        Map<UUID, Map<UUID, Map<UUID, StudentMarkInput>>> markIndex =
                CieTotalCalculator.indexMarks(input.marks());

        List<CourseOutcomeInput> sortedCos = input.courseOutcomes().stream()
                .sorted(Comparator.comparingInt(CourseOutcomeInput::coNumber)
                        .thenComparing(co -> co.id().toString()))
                .toList();
        List<StudentInput> sortedStudents = input.students().stream()
                .sorted(Comparator.comparing(s -> s.studentId().toString()))
                .toList();

        List<MappedQuestion> mappedQuestions = collectMappedFormativeQuestions(input, policy);

        List<StudentCoResult> results = new ArrayList<>();
        for (StudentInput student : sortedStudents) {
            Map<UUID, Map<UUID, StudentMarkInput>> studentMarks =
                    markIndex.getOrDefault(student.studentId(), Map.of());
            for (CourseOutcomeInput co : sortedCos) {
                results.add(calculateForStudentCo(student, co, mappedQuestions, studentMarks, policy));
            }
        }
        return results;
    }

    private List<MappedQuestion> collectMappedFormativeQuestions(
            CalculationInput input, CalculationPolicy policy) {
        List<MappedQuestion> list = new ArrayList<>();
        input.assessments().stream()
                .filter(a -> CalculationValidator.isIncludedFormativeAssessment(a, policy))
                .sorted(Comparator.comparing(a -> a.assessmentId().toString()))
                .forEach(assessment -> assessment.questions().stream()
                        .sorted(Comparator.comparingInt(QuestionInput::sequenceNo)
                                .thenComparing(q -> q.questionId().toString()))
                        .forEach(question -> {
                            for (QuestionCoMappingInput mapping : question.coMappings()) {
                                list.add(new MappedQuestion(assessment, question, mapping));
                            }
                        }));
        return list;
    }

    private StudentCoResult calculateForStudentCo(
            StudentInput student,
            CourseOutcomeInput co,
            List<MappedQuestion> allMappedQuestions,
            Map<UUID, Map<UUID, StudentMarkInput>> studentMarks,
            CalculationPolicy policy) {

        BigDecimal earned = BigDecimal.ZERO;
        BigDecimal max = BigDecimal.ZERO;
        int mappedCount = 0;

        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (MarkStatusType status : MarkStatusType.values()) {
            statusCounts.put(status.name(), 0);
        }

        List<Map<String, Object>> evidence = new ArrayList<>();
        for (MappedQuestion mq : allMappedQuestions) {
            if (!mq.mapping().courseOutcomeId().equals(co.id())) {
                continue;
            }
            mappedCount++;
            StudentMarkInput mark = studentMarks
                    .getOrDefault(mq.assessment().assessmentId(), Map.of())
                    .get(mq.question().questionId());

            MarkStatusType status = mark == null ? MarkStatusType.NOT_ENTERED : mark.markStatus();
            statusCounts.merge(status.name(), 1, Integer::sum);

            BigDecimal weight = mq.mapping().mappingWeight();
            BigDecimal weightedQuestionMax = mq.question().maxMarks().multiply(weight);

            boolean includeInDenominator = false;
            BigDecimal contribution = BigDecimal.ZERO;

            if (status == MarkStatusType.ENTERED) {
                includeInDenominator = true;
                contribution = mark.obtainedMarks().multiply(weight);
            } else if (ruleFor(status, policy) == MarkInclusionRuleType.COUNT_AS_ZERO) {
                includeInDenominator = true;
                contribution = BigDecimal.ZERO;
            }

            if (includeInDenominator) {
                earned = earned.add(contribution);
                max = max.add(weightedQuestionMax);
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("assessmentId", mq.assessment().assessmentId().toString());
            item.put("assessmentName", mq.assessment().assessmentName());
            item.put("questionId", mq.question().questionId().toString());
            item.put("questionLabel", mq.question().questionLabel());
            item.put("mappingId", mq.mapping().mappingId() == null ? null : mq.mapping().mappingId().toString());
            item.put("mappingWeight", weight);
            item.put("questionMaxMarks", mq.question().maxMarks());
            item.put("markStatus", status.name());
            item.put("obtainedMarks", mark == null ? null : mark.obtainedMarks());
            item.put("includedInDenominator", includeInDenominator);
            evidence.add(item);
        }

        BigDecimal earnedScaled = earned.setScale(2, policy.roundingMode());
        BigDecimal maxScaled = max.setScale(2, policy.roundingMode());

        BigDecimal percentageExact = null;
        BigDecimal percentage = null;
        boolean countedInDenominator = max.compareTo(BigDecimal.ZERO) > 0;

        if (countedInDenominator) {
            BigDecimal scaledHundred = earned.multiply(HUNDRED);
            percentageExact = scaledHundred.divide(max, EXACT_SCALE, RoundingMode.HALF_UP);
            percentage = scaledHundred.divide(max, policy.scale(), policy.roundingMode());
        }

        Map<String, Object> explanation = new LinkedHashMap<>();
        explanation.put("formulaId", "STUDENT_CO_PERCENT_V1");
        explanation.put("policyVersionId", policy.policyVersionId().toString());
        explanation.put("policyVersion", policy.versionLabel());
        explanation.put("rounding", Map.of("mode", policy.roundingMode().name(), "scale", policy.scale()));
        explanation.put("markInclusionRules", Map.of(
                "NOT_ENTERED", policy.missingMarkRule().name(),
                "ABSENT", policy.absentMarkRule().name(),
                "WITHHELD", policy.withheldMarkRule().name(),
                "EXEMPT", policy.exemptMarkRule().name()));
        explanation.put("statusCounts", statusCounts);
        explanation.put("earnedMarks", earnedScaled);
        explanation.put("maxMarks", maxScaled);
        explanation.put("percentageExact", percentageExact);
        explanation.put("percentage", percentage);
        explanation.put("questions", evidence);

        return new StudentCoResult(
                student.studentId(),
                co.id(),
                co.coCode(),
                earnedScaled,
                maxScaled,
                percentageExact,
                percentage,
                mappedCount,
                countedInDenominator,
                explanation);
    }

    static MarkInclusionRuleType ruleFor(MarkStatusType status, CalculationPolicy policy) {
        return switch (status) {
            case ENTERED -> MarkInclusionRuleType.COUNT_AS_ZERO;
            case NOT_ENTERED -> policy.missingMarkRule();
            case ABSENT -> policy.absentMarkRule();
            case WITHHELD -> policy.withheldMarkRule();
            case EXEMPT -> policy.exemptMarkRule();
        };
    }

    private record MappedQuestion(
            AssessmentInput assessment,
            QuestionInput question,
            QuestionCoMappingInput mapping) {
    }
}
