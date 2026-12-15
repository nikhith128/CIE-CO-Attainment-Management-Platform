package com.cie.attainment.calculation.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.ChoiceGroupInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.SelectionRuleType;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationResult.CourseCoAttainmentResult;
import com.cie.attainment.calculation.engine.CalculationResult.StudentCoResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DefaultCalculationEngineTest {

    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID CO1 = UUID.randomUUID();
    private static final UUID S1 = UUID.randomUUID();
    private static final UUID A1 = UUID.randomUUID();
    private static final UUID Q1 = UUID.randomUUID();
    private static final UUID SUMM_ASSESSMENT = UUID.randomUUID();
    private static final UUID SUMM_Q = UUID.randomUUID();

    private final DefaultCalculationEngine engine = new DefaultCalculationEngine();

    @Test
    void roundsUpStudentCoPercentageAndNeverUsesHalfUp() {
        // 1/3*100 = 33.333... so ROUNDUP(2)=33.34 (HALF_UP would be 33.33)
        CalculationInput input = inputWithSingleCoMark("1", "3", MarkStatusType.ENTERED);
        CalculationResult result = engine.calculate(input, policy());

        StudentCoResult row = result.studentCoResults().get(0);
        assertThat(row.percentageExact()).isEqualByComparingTo("33.33333333");
        assertThat(row.percentage()).isEqualByComparingTo("33.34");
        assertThat(row.percentage().scale()).isEqualTo(2);
    }

    @Test
    void levelBoundariesUseConfiguredThresholds() {
        CalculationPolicy p = policy();
        assertThat(levelForMeetingCount(4, 10, p)).isEqualByComparingTo("0"); // 40
        assertThat(levelForMeetingCount(5, 10, p)).isEqualByComparingTo("1"); // 50
        assertThat(levelForMeetingCount(6, 10, p)).isEqualByComparingTo("2"); // 60
        assertThat(levelForMeetingCount(7, 10, p)).isEqualByComparingTo("3"); // 70

        assertThat(AttainmentCalculator.toLevel(new BigDecimal("49.99"), p)).isEqualByComparingTo("0");
        assertThat(AttainmentCalculator.toLevel(new BigDecimal("50.00"), p)).isEqualByComparingTo("1");
        assertThat(AttainmentCalculator.toLevel(new BigDecimal("59.99"), p)).isEqualByComparingTo("1");
        assertThat(AttainmentCalculator.toLevel(new BigDecimal("60.00"), p)).isEqualByComparingTo("2");
        assertThat(AttainmentCalculator.toLevel(new BigDecimal("69.99"), p)).isEqualByComparingTo("2");
        assertThat(AttainmentCalculator.toLevel(new BigDecimal("70.00"), p)).isEqualByComparingTo("3");
    }

    @Test
    void zeroMaxMarksYieldsNullPercentageAndNotCounted() {
        // no mapped contribution -> max 0, excluded from denominator (fail-safe)
        AssessmentInput noMapAssessment = new AssessmentInput(
                A1, "CIE-1", "CIE_I", AssessmentCategoryType.FORMATIVE, new BigDecimal("50"),
                List.of(),
                List.of(new QuestionInput(Q1, null, null, 1, "Q1", new BigDecimal("10"), List.of(), true)));
        CalculationInput in = new CalculationInput(COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(S1, "S1", "Student 1")),
                List.of(noMapAssessment), List.of(), List.of(), null);

        CalculationResult result = engine.calculate(in, policy());
        StudentCoResult row = result.studentCoResults().get(0);
        assertThat(row.maxMarks()).isEqualByComparingTo("0.00");
        assertThat(row.percentage()).isNull();
        assertThat(row.countedInDenominator()).isFalse();
    }

    @Test
    void absentCountsAsZeroWhenConfiguredAndWithheldExcluded() {
        CalculationPolicy p = policy(MarkInclusionRuleType.COUNT_AS_ZERO, MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR);

        CalculationResult absent = engine.calculate(inputWithSingleCoMark(null, "10", MarkStatusType.ABSENT), p);
        StudentCoResult absentRow = absent.studentCoResults().get(0);
        assertThat(absentRow.earnedMarks()).isEqualByComparingTo("0.00");
        assertThat(absentRow.maxMarks()).isEqualByComparingTo("10.00");
        assertThat(absentRow.percentage()).isEqualByComparingTo("0.00");
        assertThat(absentRow.countedInDenominator()).isTrue();

        CalculationResult withheld = engine.calculate(inputWithSingleCoMark(null, "10", MarkStatusType.WITHHELD), p);
        StudentCoResult withheldRow = withheld.studentCoResults().get(0);
        assertThat(withheldRow.maxMarks()).isEqualByComparingTo("0.00");
        assertThat(withheldRow.percentage()).isNull();
        assertThat(withheldRow.countedInDenominator()).isFalse();
    }

    @Test
    void deterministicSameInputSameHashAndResult() {
        CalculationPolicy p = policy();
        CalculationInput input = inputWithSingleCoMark("8", "10", MarkStatusType.ENTERED);
        CalculationResult r1 = engine.calculate(input, p);
        CalculationResult r2 = engine.calculate(input, p);

        assertThat(r1.inputHash()).isEqualTo(r2.inputHash());
        assertThat(r1.studentCoResults()).isEqualTo(r2.studentCoResults());
        assertThat(r1.coAttainments()).isEqualTo(r2.coAttainments());
    }

    @Test
    void choiceGroupBestOfSelectsHighestBundle() {
        UUID g = UUID.randomUUID();
        UUID qA = UUID.randomUUID();
        UUID qB = UUID.randomUUID();
        ChoiceGroupInput group = new ChoiceGroupInput(g, 1, "G1", SelectionRuleType.BEST_OF, 1, null);
        QuestionInput qa = new QuestionInput(qA, g, "A", 1, "1a", new BigDecimal("10"),
                List.of(new QuestionCoMappingInput(UUID.randomUUID(), CO1, BigDecimal.ONE)), false);
        QuestionInput qb = new QuestionInput(qB, g, "B", 2, "1b", new BigDecimal("10"),
                List.of(new QuestionCoMappingInput(UUID.randomUUID(), CO1, BigDecimal.ONE)), false);

        AssessmentInput assessment = new AssessmentInput(A1, "CIE-1", "CIE_I", AssessmentCategoryType.FORMATIVE,
                new BigDecimal("50"), List.of(group), List.of(qa, qb));
        CalculationInput input = new CalculationInput(COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(S1, "S1", "Student 1")),
                List.of(assessment),
                List.of(new StudentMarkInput(S1, A1, qA, MarkStatusType.ENTERED, new BigDecimal("3")),
                        new StudentMarkInput(S1, A1, qB, MarkStatusType.ENTERED, new BigDecimal("9"))),
                List.of(), null);

        CalculationResult result = engine.calculate(input, policy());
        // CIE total applies best-of choice group.
        assertThat(result.assessmentTotals().get(0).totalMarks()).isEqualByComparingTo("9.00");
        // CO calculator sums mapped question evidence (both options mapped to same CO) = 12.00.
        assertThat(result.studentCoResults().get(0).earnedMarks()).isEqualByComparingTo("12.00");
    }

    @Test
    void missingFormativeMappingFailsClosed() {
        AssessmentInput assessment = new AssessmentInput(A1, "CIE-1", "CIE_I", AssessmentCategoryType.FORMATIVE,
                new BigDecimal("50"), List.of(),
                List.of(new QuestionInput(Q1, null, null, 1, "Q1", new BigDecimal("10"), List.of(), false)));
        CalculationInput in = new CalculationInput(COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(S1, "S1", "Student 1")),
                List.of(assessment), List.of(), List.of(), null);

        assertThatThrownBy(() -> engine.calculate(in, policy()))
                .isInstanceOf(CalculationException.class)
                .satisfies(ex -> assertThat(((CalculationException) ex).errorCode())
                        .isEqualTo(CalculationErrorCode.MAPPING_INCOMPLETE));
    }

    private BigDecimal levelForMeetingCount(int meeting, int total, CalculationPolicy p) {
        List<StudentInput> students = new ArrayList<>();
        List<StudentMarkInput> marks = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            UUID sid = UUID.nameUUIDFromBytes(("s" + i).getBytes());
            students.add(new StudentInput(sid, "S" + i, "Student " + i));
            BigDecimal obtained = i < meeting ? new BigDecimal("10") : BigDecimal.ZERO;
            marks.add(new StudentMarkInput(sid, A1, Q1, MarkStatusType.ENTERED, obtained));
            marks.add(new StudentMarkInput(sid, SUMM_ASSESSMENT, SUMM_Q, MarkStatusType.ENTERED, new BigDecimal("60")));
        }
        AssessmentInput formative = new AssessmentInput(A1, "CIE-1", "CIE_I", AssessmentCategoryType.FORMATIVE,
                new BigDecimal("10"), List.of(),
                List.of(new QuestionInput(Q1, null, null, 1, "Q1", new BigDecimal("10"),
                        List.of(new QuestionCoMappingInput(UUID.randomUUID(), CO1, BigDecimal.ONE)), false)));
        AssessmentInput summ = new AssessmentInput(SUMM_ASSESSMENT, "SEE", "SEE", AssessmentCategoryType.SUMMATIVE,
                new BigDecimal("100"), List.of(),
                List.of(new QuestionInput(SUMM_Q, null, null, 1, "SEE", new BigDecimal("100"), List.of(), true)));
        CalculationInput in = new CalculationInput(COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)), students, List.of(formative, summ), marks, List.of(), null);
        CalculationResult r = engine.calculate(in, p);
        CourseCoAttainmentResult co = r.coAttainments().get(0);
        return co.formativeLevel();
    }

    private CalculationInput inputWithSingleCoMark(String obtained, String max, MarkStatusType status) {
        QuestionInput q = new QuestionInput(Q1, null, null, 1, "Q1", new BigDecimal(max),
                List.of(new QuestionCoMappingInput(UUID.randomUUID(), CO1, BigDecimal.ONE)), false);
        AssessmentInput assessment = new AssessmentInput(A1, "CIE-1", "CIE_I", AssessmentCategoryType.FORMATIVE,
                new BigDecimal(max), List.of(), List.of(q));
        BigDecimal obtainedValue = obtained == null ? null : new BigDecimal(obtained);
        List<StudentMarkInput> marks = List.of(new StudentMarkInput(S1, A1, Q1, status, obtainedValue));
        return new CalculationInput(COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(S1, "S1", "Student 1")),
                List.of(assessment), marks, List.of(), null);
    }

    private CalculationPolicy policy() {
        return policy(MarkInclusionRuleType.COUNT_AS_ZERO, MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR);
    }

    private CalculationPolicy policy(MarkInclusionRuleType absentRule, MarkInclusionRuleType withheldRule) {
        return new CalculationPolicy(
                UUID.randomUUID(), "v1",
                new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("90"), new BigDecimal("10"),
                new BigDecimal("60"), new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                2, RoundingMode.UP,
                MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR, absentRule, withheldRule, MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR,
                new CalculationPolicy.SummativeSourceConfig("SEE", "SEE", new BigDecimal("100"), true),
                CoAverageBlankRuleType.EXCLUDE_BLANK, true,
                null);
    }
}
