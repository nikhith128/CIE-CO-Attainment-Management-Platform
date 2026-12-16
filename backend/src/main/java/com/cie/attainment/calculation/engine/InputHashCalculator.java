package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.AssessmentInput;
import com.cie.attainment.calculation.engine.CalculationInput.AttendanceInput;
import com.cie.attainment.calculation.engine.CalculationInput.ChoiceGroupInput;
import com.cie.attainment.calculation.engine.CalculationInput.CourseOutcomeInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionCoMappingInput;
import com.cie.attainment.calculation.engine.CalculationInput.QuestionInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentInput;
import com.cie.attainment.calculation.engine.CalculationInput.StudentMarkInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyCoLink;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyInput;
import com.cie.attainment.calculation.engine.CalculationInput.SurveyQuestionInput;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Computes a deterministic 64-character lowercase SHA-256 hash over normalized policy and input
 * structures (matching {@code calculation_runs.input_hash}).
 */
public final class InputHashCalculator {

    private InputHashCalculator() {
    }

    public static String compute(CalculationInput input, CalculationPolicy policy) {
        StringBuilder sb = new StringBuilder(2048);

        appendField(sb, "courseId", input.courseId());
        appendField(sb, "policyVersionId", policy.policyVersionId());
        appendField(sb, "versionLabel", policy.versionLabel());
        appendDecimal(sb, "at1", policy.at1());
        appendDecimal(sb, "at2", policy.at2());
        appendDecimal(sb, "at3", policy.at3());
        appendDecimal(sb, "at4", policy.at4());
        appendDecimal(sb, "target", policy.targetStudentScorePct());
        appendDecimal(sb, "ax1", policy.ax1());
        appendDecimal(sb, "ax2", policy.ax2());
        appendDecimal(sb, "ax3", policy.ax3());
        appendField(sb, "scale", policy.scale());
        appendField(sb, "roundingMode", policy.roundingMode());
        appendField(sb, "missingMarkRule", policy.missingMarkRule());
        appendField(sb, "absentMarkRule", policy.absentMarkRule());
        appendField(sb, "withheldMarkRule", policy.withheldMarkRule());
        appendField(sb, "exemptMarkRule", policy.exemptMarkRule());
        appendField(sb, "coAverageBlankRule", policy.coAverageBlankRule());
        appendField(sb, "includeAssignmentsInCie", policy.includeAssignmentsInCie());

        if (policy.summativeSource() != null) {
            appendField(sb, "sumSrc", policy.summativeSource().sourceCode());
            appendField(sb, "sumType", policy.summativeSource().assessmentType());
            appendDecimal(sb, "sumMax", policy.summativeSource().maxMarks());
            appendField(sb, "sumWide", policy.summativeSource().applyCourseWide());
        } else {
            appendField(sb, "sumSrc", null);
        }

        if (policy.surveyPolicyConfig() != null) {
            appendField(sb, "srvEnabled", policy.surveyPolicyConfig().indirectEnabled());
            appendField(sb, "srvQ6", policy.surveyPolicyConfig().q6Rule());
            appendField(sb, "srvAgg", policy.surveyPolicyConfig().coAggregation());
            if (policy.surveyPolicyConfig().minResponseRatePct() != null
                    && policy.surveyPolicyConfig().minResponseRatePct().compareTo(BigDecimal.ZERO) > 0) {
                appendDecimal(sb, "srvMinRate", policy.surveyPolicyConfig().minResponseRatePct());
            }
        }

        input.courseOutcomes().stream()
                .sorted(Comparator.comparingInt(CourseOutcomeInput::coNumber)
                        .thenComparing(co -> co.id().toString()))
                .forEach(co -> {
                    appendField(sb, "coId", co.id());
                    appendField(sb, "coNo", co.coNumber());
                    appendField(sb, "coCode", co.coCode());
                    appendDecimal(sb, "coTarget", co.targetValueOverride());
                });

        input.students().stream()
                .sorted(Comparator.comparing(s -> s.studentId().toString()))
                .forEach(s -> {
                    appendField(sb, "stuId", s.studentId());
                    appendField(sb, "usn", s.usn());
                });

        input.assessments().stream()
                .sorted(Comparator.comparing(a -> a.assessmentId().toString()))
                .forEach(a -> appendAssessment(sb, a));

        input.marks().stream()
                .sorted(Comparator.comparing((StudentMarkInput m) -> m.studentId().toString())
                        .thenComparing(m -> m.assessmentId().toString())
                        .thenComparing(m -> m.questionId().toString()))
                .forEach(m -> {
                    appendField(sb, "mStu", m.studentId());
                    appendField(sb, "mAsm", m.assessmentId());
                    appendField(sb, "mQ", m.questionId());
                    appendField(sb, "mSt", m.markStatus());
                    appendDecimal(sb, "mVal", m.obtainedMarks());
                });

        input.attendance().stream()
                .sorted(Comparator.comparing((AttendanceInput att) -> att.studentId().toString())
                        .thenComparing(att -> att.assessmentId() == null ? "" : att.assessmentId().toString()))
                .forEach(att -> {
                    appendField(sb, "aStu", att.studentId());
                    appendField(sb, "aAsm", att.assessmentId());
                    appendField(sb, "aAtt", att.attendedClasses());
                    appendField(sb, "aCond", att.conductedClasses());
                });

        appendSurvey(sb, input.survey());
        appendCieScheme(sb, input.cieScheme());
        appendPoPsoMappings(sb, input.poPsoMappings());

        return sha256Hex(sb.toString());
    }

    private static void appendAssessment(StringBuilder sb, AssessmentInput a) {
        appendField(sb, "asmId", a.assessmentId());
        appendField(sb, "asmType", a.assessmentType());
        appendField(sb, "asmCat", a.assessmentCategory());
        if (a.componentLabel() != null && !a.componentLabel().isBlank()) {
            appendField(sb, "asmLbl", a.componentLabel());
        }
        appendDecimal(sb, "asmMax", a.maxMarks());

        a.choiceGroups().stream()
                .sorted(Comparator.comparingInt(ChoiceGroupInput::groupNo)
                        .thenComparing(g -> g.choiceGroupId().toString()))
                .forEach(g -> {
                    appendField(sb, "cgId", g.choiceGroupId());
                    appendField(sb, "cgRule", g.selectionRule());
                    appendField(sb, "cgPick", g.pickCount());
                    appendField(sb, "cgTopN", g.customTopN());
                });

        a.questions().stream()
                .sorted(Comparator.comparingInt(QuestionInput::sequenceNo)
                        .thenComparing(q -> q.questionId().toString()))
                .forEach(q -> {
                    appendField(sb, "qId", q.questionId());
                    appendField(sb, "qCg", q.choiceGroupId());
                    appendField(sb, "qOpt", q.optionKey());
                    appendField(sb, "qLbl", q.questionLabel());
                    appendDecimal(sb, "qMax", q.maxMarks());
                    appendField(sb, "qEx", q.coMappingExempt());
                    q.coMappings().stream()
                            .sorted(Comparator.comparing(m -> m.courseOutcomeId().toString()))
                            .forEach((QuestionCoMappingInput m) -> {
                                appendField(sb, "qmCo", m.courseOutcomeId());
                                appendDecimal(sb, "qmW", m.mappingWeight());
                            });
                });
    }

    private static void appendSurvey(StringBuilder sb, SurveyInput survey) {
        if (survey == null) {
            appendField(sb, "survey", null);
            return;
        }
        appendField(sb, "surveyId", survey.surveyId());
        appendField(sb, "surveyClosed", survey.closed());
        appendField(sb, "surveyResp", survey.respondentCount());
        survey.questions().stream()
                .sorted(Comparator.comparingInt(SurveyQuestionInput::sequenceNo)
                        .thenComparing(q -> q.questionId().toString()))
                .forEach(q -> {
                    appendField(sb, "sqId", q.questionId());
                    appendField(sb, "sqInc", q.includeInAttainment());
                    q.countedRatingValues().stream().sorted().forEach(v -> appendField(sb, "sqRate", v));
                    q.mappedCos().stream()
                            .sorted(Comparator.comparing(c -> c.courseOutcomeId().toString()))
                            .forEach((SurveyCoLink c) -> {
                                appendField(sb, "sqCo", c.courseOutcomeId());
                                appendDecimal(sb, "sqCoW", c.weight());
                            });
                    q.ratingCounts().entrySet().stream()
                            .sorted(Map.Entry.comparingByKey())
                            .forEach(e -> {
                                appendField(sb, "sqKey", e.getKey());
                                appendField(sb, "sqCnt", e.getValue());
                            });
                });
    }

    private static void appendCieScheme(StringBuilder sb, CieSchemeInput scheme) {
        if (scheme == null) {
            return;
        }
        appendField(sb, "schId", scheme.schemeId());
        appendField(sb, "schType", scheme.courseType());
        appendDecimal(sb, "schMax", scheme.maxTotalMarks());
        appendDecimal(sb, "schMin", scheme.minTotalMarks());
        scheme.components().forEach(c -> {
            appendField(sb, "schC", c.code());
            appendField(sb, "schK", c.kind());
            appendField(sb, "schLbl", c.componentLabel());
            appendDecimal(sb, "schCMax", c.maxMarks());
            appendDecimal(sb, "schCMin", c.minPassMarks());
            appendField(sb, "schCSc", c.scale());
            appendField(sb, "schCRnd", c.roundingMode());
            c.assessmentTypes().forEach(t -> appendField(sb, "schCTp", t));
            c.improvementReplacements().forEach(r -> {
                appendField(sb, "schRS", r.sourceType());
                appendField(sb, "schRT", r.targetType());
                appendField(sb, "schRM", r.mode());
            });
        });
    }

    private static void appendPoPsoMappings(
            StringBuilder sb, List<CalculationInput.PoPsoMappingInput> mappings) {
        if (mappings == null || mappings.isEmpty()) {
            return;
        }
        mappings.stream()
                .sorted(Comparator.comparing((CalculationInput.PoPsoMappingInput m) -> m.targetType().name())
                        .thenComparing(m -> m.targetId().toString())
                        .thenComparing(m -> m.courseOutcomeId().toString()))
                .forEach(m -> {
                    appendField(sb, "poT", m.targetType());
                    appendField(sb, "poId", m.targetId());
                    appendField(sb, "poCo", m.courseOutcomeId());
                    appendField(sb, "poStr", m.strength());
                });
    }

    private static void appendDecimal(StringBuilder sb, String key, BigDecimal value) {
        if (value == null) {
            appendField(sb, key, null);
        } else {
            BigDecimal normalized = value.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO
                    : value.stripTrailingZeros();
            appendField(sb, key, normalized.toPlainString());
        }
    }

    private static void appendField(StringBuilder sb, String key, Object value) {
        sb.append(key).append('=');
        if (value == null) {
            sb.append("<null>;");
        } else {
            String str = value.toString();
            sb.append(str.length()).append(':').append(str).append(';');
        }
    }

    private static String sha256Hex(String canonical) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
