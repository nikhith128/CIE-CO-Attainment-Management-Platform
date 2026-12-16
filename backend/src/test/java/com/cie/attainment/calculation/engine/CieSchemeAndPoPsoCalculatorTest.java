package com.cie.attainment.calculation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentCategoryType;
import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.MarkStatusType;
import com.cie.attainment.calculation.engine.CalculationInput.PoPsoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.PoPsoTargetType;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyCoLink;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyQuestionInput;
import com.cie.attainment.calculation.engine.CalculationPolicy.CesCoAggregationType;
import com.cie.attainment.calculation.engine.CalculationPolicy.CesQ6RuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.SurveyPolicyConfig;
import com.cie.attainment.calculation.engine.CalculationResult.PoPsoCalculationResult;
import com.cie.attainment.calculation.engine.CalculationResult.StudentCieSchemeResult;
import com.cie.attainment.calculation.engine.CieSchemeInput.ComponentKind;
import com.cie.attainment.calculation.engine.CieSchemeInput.ImprovementReplacement;
import com.cie.attainment.calculation.engine.CieSchemeInput.ReplacementMode;
import com.cie.attainment.calculation.engine.CieSchemeInput.SchemeComponent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CieSchemeAndPoPsoCalculatorTest {

    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID CO1 = UUID.randomUUID();
    private static final UUID CO2 = UUID.randomUUID();
    private static final UUID PO1 = UUID.randomUUID();
    private static final UUID PSO1 = UUID.randomUUID();

    private final DefaultCalculationEngine engine = new DefaultCalculationEngine();

    @Test
    void theorySchemeComputesAverageHalfUpPlusAssignmentsAndImprovementOnlyIfHigher() {
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();

        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID imp = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();
        UUID a3 = UUID.randomUUID();
        UUID qT1 = UUID.randomUUID();
        UUID qT2 = UUID.randomUUID();
        UUID qImp = UUID.randomUUID();
        UUID qA1 = UUID.randomUUID();
        UUID qA2 = UUID.randomUUID();
        UUID qA3 = UUID.randomUUID();

        List<AssessmentInput> assessments = List.of(
                singleQAssessment(t1, "CIE Test 1", "CIE_I", null, "25", qT1, CO1),
                singleQAssessment(t2, "CIE Test 2", "CIE_II", null, "25", qT2, CO1),
                singleQAssessment(imp, "Improvement", "IMPROVEMENT", null, "25", qImp, CO1),
                singleQAssessment(a1, "Assignment 1", "ASSIGNMENT", "A1", "10", qA1, CO1),
                singleQAssessment(a2, "Assignment 2", "ASSIGNMENT", "A2", "10", qA2, CO1),
                singleQAssessment(a3, "Assignment 3", "ASSIGNMENT", "A3", "5", qA3, CO1));

        // Student 1: Test1=12, Imp=18 (replaces -> 18), Test2=19 -> avg=18.5 -> HALF_UP = 19
        // + 8 + 9 + 4 = 40.00
        // Student 2: Test1=20, Imp=15 (kept 20!), Test2=20 -> avg=20 + 7 + 8 + 5 = 40.00
        List<StudentMarkInput> marks = List.of(
                mark(s1, t1, qT1, "12"), mark(s1, imp, qImp, "18"), mark(s1, t2, qT2, "19"),
                mark(s1, a1, qA1, "8"), mark(s1, a2, qA2, "9"), mark(s1, a3, qA3, "4"),
                mark(s2, t1, qT1, "20"), mark(s2, imp, qImp, "15"), mark(s2, t2, qT2, "20"),
                mark(s2, a1, qA1, "7"), mark(s2, a2, qA2, "8"), mark(s2, a3, qA3, "5"));

        CieSchemeInput theoryScheme = new CieSchemeInput(
                UUID.randomUUID(), "THEORY", "Theory 50",
                new BigDecimal("50"), null,
                List.of(
                        new SchemeComponent("TEST_AVG", "CIE Tests Avg", ComponentKind.AVERAGE,
                                List.of("CIE_I", "CIE_II"), null, new BigDecimal("25"), null,
                                0, RoundingMode.HALF_UP,
                                List.of(new ImprovementReplacement("IMPROVEMENT", "CIE_I", ReplacementMode.MAX_IF_HIGHER))),
                        new SchemeComponent("A1", "Assignment 1", ComponentKind.COMPONENT,
                                List.of("ASSIGNMENT"), "A1", new BigDecimal("10"), null, 2, RoundingMode.HALF_UP, List.of()),
                        new SchemeComponent("A2", "Assignment 2", ComponentKind.COMPONENT,
                                List.of("ASSIGNMENT"), "A2", new BigDecimal("10"), null, 2, RoundingMode.HALF_UP, List.of()),
                        new SchemeComponent("A3", "Assignment 3", ComponentKind.COMPONENT,
                                List.of("ASSIGNMENT"), "A3", new BigDecimal("5"), null, 2, RoundingMode.HALF_UP, List.of())));

        CalculationInput input = new CalculationInput(
                COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(s1, "1XX24CS001", "Aarav Test"),
                        new StudentInput(s2, "1XX24CS002", "Diya Test")),
                assessments, marks, List.of(), null, theoryScheme, List.of());

        CalculationResult result = engine.calculate(input, basePolicy(SurveyPolicyConfig.disabled()));
        assertThat(result.cieSchemeResults()).hasSize(2);

        StudentCieSchemeResult r1 = result.cieSchemeResults().stream()
                .filter(r -> r.studentId().equals(s1)).findFirst().orElseThrow();
        assertThat(r1.totalCieMarks()).isEqualByComparingTo("40.00");
        assertThat(r1.meetsMinimums()).isTrue();

        StudentCieSchemeResult r2 = result.cieSchemeResults().stream()
                .filter(r -> r.studentId().equals(s2)).findFirst().orElseThrow();
        assertThat(r2.totalCieMarks()).isEqualByComparingTo("40.00");
        assertThat(r2.meetsMinimums()).isTrue();
    }

    @Test
    void integratedSchemeEnforcesTenInTheoryAndTenInLab() {
        UUID sPass = UUID.randomUUID();
        UUID sFailLab = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID lab = UUID.randomUUID();
        UUID qT1 = UUID.randomUUID();
        UUID qT2 = UUID.randomUUID();
        UUID qLab = UUID.randomUUID();

        CieSchemeInput integrated = new CieSchemeInput(
                UUID.randomUUID(), "INTEGRATED", "Integrated 50",
                new BigDecimal("50"), new BigDecimal("20"),
                List.of(
                        new SchemeComponent("TEST_AVG", "Theory Tests Avg", ComponentKind.AVERAGE,
                                List.of("CIE_I", "CIE_II"), null, new BigDecimal("25"), new BigDecimal("10"),
                                0, RoundingMode.HALF_UP, List.of()),
                        new SchemeComponent("LAB", "Lab Component", ComponentKind.COMPONENT,
                                List.of("LAB"), "LAB", new BigDecimal("25"), new BigDecimal("10"),
                                2, RoundingMode.HALF_UP, List.of())));

        List<AssessmentInput> assessments = List.of(
                singleQAssessment(t1, "CIE-1", "CIE_I", null, "25", qT1, CO1),
                singleQAssessment(t2, "CIE-2", "CIE_II", null, "25", qT2, CO1),
                singleQAssessment(lab, "Lab Internal", "LAB", "LAB", "25", qLab, CO1));

        // sPass: theory=10, lab=15 -> 25 (>=10 both) -> pass
        // sFailLab: theory=20, lab=9 -> 29 total, but fails lab min 10 -> meetsMinimums = false!
        List<StudentMarkInput> marks = List.of(
                mark(sPass, t1, qT1, "10"), mark(sPass, t2, qT2, "10"), mark(sPass, lab, qLab, "15"),
                mark(sFailLab, t1, qT1, "20"), mark(sFailLab, t2, qT2, "20"), mark(sFailLab, lab, qLab, "9"));

        CalculationInput input = new CalculationInput(
                COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(sPass, "1XX24CS010", "Kiran Sample"),
                        new StudentInput(sFailLab, "1XX24CS011", "Meera Sample")),
                assessments, marks, List.of(), null, integrated, List.of());

        CalculationResult result = engine.calculate(input, basePolicy(SurveyPolicyConfig.disabled()));
        StudentCieSchemeResult passRes = result.cieSchemeResults().stream()
                .filter(r -> r.studentId().equals(sPass)).findFirst().orElseThrow();
        StudentCieSchemeResult failRes = result.cieSchemeResults().stream()
                .filter(r -> r.studentId().equals(sFailLab)).findFirst().orElseThrow();

        assertThat(passRes.totalCieMarks()).isEqualByComparingTo("25.00");
        assertThat(passRes.meetsMinimums()).isTrue();
        assertThat(failRes.totalCieMarks()).isEqualByComparingTo("29.00");
        assertThat(failRes.meetsMinimums()).isFalse();
    }

    @Test
    void customLabOnlyCourseTypeWorksWithoutCodeChanges() {
        UUID s1 = UUID.randomUUID();
        UUID lab1 = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();

        CieSchemeInput labOnly = new CieSchemeInput(
                UUID.randomUUID(), "LAB_ONLY", "Lab Only 50",
                new BigDecimal("50"), new BigDecimal("20"),
                List.of(new SchemeComponent("LAB_TOTAL", "Continuous Lab", ComponentKind.SUM,
                        List.of("LAB"), null, new BigDecimal("50"), new BigDecimal("20"),
                        2, RoundingMode.HALF_UP, List.of())));

        CalculationInput input = new CalculationInput(
                COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(s1, "1XX24CS020", "Rohan Demo")),
                List.of(singleQAssessment(lab1, "Lab 50", "LAB", null, "50", q1, CO1)),
                List.of(mark(s1, lab1, q1, "42")),
                List.of(), null, labOnly, List.of());

        CalculationResult result = engine.calculate(input, basePolicy(SurveyPolicyConfig.disabled()));
        assertThat(result.cieSchemeResults()).hasSize(1);
        assertThat(result.cieSchemeResults().get(0).totalCieMarks()).isEqualByComparingTo("42.00");
        assertThat(result.cieSchemeResults().get(0).meetsMinimums()).isTrue();
    }

    @Test
    void poPsoCalculatorKeepsDirectAndIndirectSeparateAndExcludesZeroStrength() {
        UUID s1 = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID see = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        UUID qSee = UUID.randomUUID();

        // CO1: 100% formative (lvl 3) + 100% summative (lvl 3) -> direct = 2.70
        // CO2: 0% formative (lvl 0) + 100% summative (lvl 3) -> direct = 0*0.5 + 3*0.5 = 1.50
        AssessmentInput cie = new AssessmentInput(a1, "CIE-1", "CIE_I", null, AssessmentCategoryType.FORMATIVE,
                new BigDecimal("20"), List.of(), List.of(
                        new QuestionInput(q1, null, null, 1, "Q1", new BigDecimal("10"),
                                List.of(new QuestionCoMappingInput(UUID.randomUUID(), CO1, BigDecimal.ONE)), false),
                        new QuestionInput(q2, null, null, 2, "Q2", new BigDecimal("10"),
                                List.of(new QuestionCoMappingInput(UUID.randomUUID(), CO2, BigDecimal.ONE)), false)));
        AssessmentInput seeAsm = new AssessmentInput(see, "SEE", "SEE", "SEE", AssessmentCategoryType.SUMMATIVE,
                new BigDecimal("50"), List.of(), List.of(
                        new QuestionInput(qSee, null, null, 1, "SEE", new BigDecimal("50"), List.of(), true)));

        List<PoPsoMappingInput> poMappings = List.of(
                new PoPsoMappingInput(UUID.randomUUID(), CO1, PoPsoTargetType.PO, PO1, "PO1", 3),
                new PoPsoMappingInput(UUID.randomUUID(), CO2, PoPsoTargetType.PO, PO1, "PO1", 2),
                new PoPsoMappingInput(UUID.randomUUID(), CO2, PoPsoTargetType.PSO, PSO1, "PSO1", 0)); // strength 0 ignored!

        SurveyInput survey = new SurveyInput(UUID.randomUUID(), true, 1, List.of(
                new SurveyQuestionInput(UUID.randomUUID(), 1, "Q1", List.of(2, 3, 4), true,
                        List.of(new SurveyCoLink(CO1, BigDecimal.ONE)), Map.of(4, 1))));

        CalculationInput input = new CalculationInput(
                COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null),
                        new CourseOutcomeInput(CO2, 2, "CO2", null)),
                List.of(new StudentInput(s1, "1XX24CS030", "Sneha Demo")),
                List.of(cie, seeAsm),
                List.of(mark(s1, a1, q1, "10"), mark(s1, a1, q2, "0"), mark(s1, see, qSee, "40")),
                List.of(), survey, null, poMappings);

        SurveyPolicyConfig surveyCfg = new SurveyPolicyConfig(
                true, CesQ6RuleType.ALL_RATINGS, CesCoAggregationType.MEAN, new BigDecimal("50"));
        CalculationResult result = engine.calculate(input, basePolicy(surveyCfg));

        assertThat(result.poPsoResults()).hasSize(2); // PO1 DIRECT & PO1 INDIRECT; PSO1 ignored because strength=0
        PoPsoCalculationResult poDirect = result.poPsoResults().stream()
                .filter(r -> r.basis().equals("DIRECT")).findFirst().orElseThrow();
        PoPsoCalculationResult poIndirect = result.poPsoResults().stream()
                .filter(r -> r.basis().equals("INDIRECT")).findFirst().orElseThrow();

        // CO1: 100% formative (lvl 3) + 100% summative (lvl 3) -> direct = 3.00 (50/50 weight)
        // CO2: 0% formative (lvl 0) + 100% summative (lvl 3) -> direct = 1.50
        // PO1 weightedSum = ROUNDUP(3.00*3/3, 2) + ROUNDUP(1.50*2/3, 2) = 3.00 + 1.00 = 4.00
        assertThat(poDirect.targetCode()).isEqualTo("PO1");
        assertThat(poDirect.weightedSum()).isEqualByComparingTo("4.00");
        assertThat(poDirect.maxWeight()).isEqualByComparingTo("5.00");
        assertThat(poDirect.mappedCoCount()).isEqualTo(2);
        assertThat(poIndirect.targetCode()).isEqualTo("PO1");
        assertThat(poIndirect.mappedCoCount()).isEqualTo(1);
    }

    @Test
    void indirectSurveySkippedWhenResponseRateBelowFiftyPercent() {
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        UUID s3 = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();

        // 1 respondent out of 3 students = 33.34% < 50%
        SurveyInput survey = new SurveyInput(UUID.randomUUID(), true, 1, List.of(
                new SurveyQuestionInput(UUID.randomUUID(), 1, "Q1", List.of(0, 1, 2, 3, 4), true,
                        List.of(new SurveyCoLink(CO1, BigDecimal.ONE)), Map.of(4, 1))));

        CalculationInput input = new CalculationInput(
                COURSE_ID,
                List.of(new CourseOutcomeInput(CO1, 1, "CO1", null)),
                List.of(new StudentInput(s1, "1XX24CS041", "U1"),
                        new StudentInput(s2, "1XX24CS042", "U2"),
                        new StudentInput(s3, "1XX24CS043", "U3")),
                List.of(singleQAssessment(a1, "CIE-1", "CIE_I", null, "10", q1, CO1)),
                List.of(mark(s1, a1, q1, "10")),
                List.of(), survey, null, List.of());

        SurveyPolicyConfig surveyCfg = new SurveyPolicyConfig(
                true, CesQ6RuleType.ALL_RATINGS, CesCoAggregationType.MEAN, new BigDecimal("50"));
        CalculationResult result = engine.calculate(input, basePolicy(surveyCfg));

        assertThat(result.coAttainments().get(0).indirectLevel()).isNull();
        assertThat(result.warnings()).anyMatch(w -> w.contains("below minimum 50"));
    }

    private AssessmentInput singleQAssessment(
            UUID id, String name, String type, String componentLabel, String max, UUID qId, UUID coId) {
        return new AssessmentInput(
                id, name, type, componentLabel, AssessmentCategoryType.FORMATIVE, new BigDecimal(max),
                List.of(), List.of(new QuestionInput(qId, null, null, 1, "Q1", new BigDecimal(max),
                        List.of(new QuestionCoMappingInput(UUID.randomUUID(), coId, BigDecimal.ONE)), false)));
    }

    private StudentMarkInput mark(UUID studentId, UUID assessmentId, UUID questionId, String obtained) {
        return new StudentMarkInput(studentId, assessmentId, questionId, MarkStatusType.ENTERED, new BigDecimal(obtained));
    }

    private CalculationPolicy basePolicy(SurveyPolicyConfig surveyCfg) {
        return new CalculationPolicy(
                UUID.randomUUID(), "provisional-v1",
                new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("100"), new BigDecimal("0"),
                new BigDecimal("60"), new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                2, RoundingMode.UP,
                MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRuleType.COUNT_AS_ZERO,
                MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR,
                new CalculationPolicy.SummativeSourceConfig("SEE", "SEE", new BigDecimal("50"), true),
                CoAverageBlankRuleType.EXCLUDE_BLANK, true,
                surveyCfg);
    }
}
