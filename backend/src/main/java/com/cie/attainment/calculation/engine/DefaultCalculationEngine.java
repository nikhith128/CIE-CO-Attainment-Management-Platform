package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.AttainmentCalculator.AttainmentSummary;
import com.cie.attainment.calculation.engine.CalculationResult.StudentAssessmentTotal;
import com.cie.attainment.calculation.engine.CalculationResult.StudentAttendanceResult;
import com.cie.attainment.calculation.engine.CalculationResult.StudentCoResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure, deterministic implementation of {@link CalculationEngine}.
 *
 * <p>Executes the documented calculation pipeline in order: validate -> hash -> CIE assessment
 * totals -> attendance -> student CO earned/max/% -> formative/summative/direct/(optional
 * indirect)/final CO attainment -> summary averages and run trace.</p>
 */
public final class DefaultCalculationEngine implements CalculationEngine {

    private final CieTotalCalculator cieTotalCalculator = new CieTotalCalculator();
    private final CieSchemeCalculator cieSchemeCalculator = new CieSchemeCalculator();
    private final AttendanceCalculator attendanceCalculator = new AttendanceCalculator();
    private final StudentCoCalculator studentCoCalculator = new StudentCoCalculator();
    private final AttainmentCalculator attainmentCalculator = new AttainmentCalculator();
    private final PoPsoCalculator poPsoCalculator = new PoPsoCalculator();

    @Override
    public CalculationResult calculate(CalculationInput input, CalculationPolicy policy) {
        CalculationValidator.validate(input, policy);

        String inputHash = InputHashCalculator.compute(input, policy);
        List<StudentAssessmentTotal> assessmentTotals =
                cieTotalCalculator.calculate(input, policy);
        List<StudentAttendanceResult> attendanceResults =
                attendanceCalculator.calculate(input.attendance(), policy);
        List<StudentCoResult> studentCoResults =
                studentCoCalculator.calculate(input, policy);
        AttainmentSummary summary =
                attainmentCalculator.calculate(input, policy, studentCoResults);

        List<String> warnings = new ArrayList<>(summary.warnings());

        Map<String, Object> runTrace = new LinkedHashMap<>();
        runTrace.put("courseId", input.courseId().toString());
        runTrace.put("policyVersionId", policy.policyVersionId().toString());
        runTrace.put("policyVersionLabel", policy.versionLabel());
        runTrace.put("inputHash", inputHash);
        runTrace.put("studentCount", input.students().size());
        runTrace.put("coCount", input.courseOutcomes().size());
        runTrace.put("assessmentCount", input.assessments().size());
        runTrace.put("includeAssignmentsInCie", policy.includeAssignmentsInCie());
        runTrace.put("coAverageBlankRule", policy.coAverageBlankRule().name());
        runTrace.put("warnings", warnings);
        runTrace.put("averages", Map.of(
                "formativePercent", nullSafe(summary.averages().formativePercentAverage()),
                "summativePercent", nullSafe(summary.averages().summativePercentAverage()),
                "direct", nullSafe(summary.averages().directAverage()),
                "indirect", nullSafe(summary.averages().indirectAverage()),
                "final", nullSafe(summary.averages().finalAverage())));

        List<CalculationResult.StudentCieSchemeResult> cieSchemeResults =
                cieSchemeCalculator.compute(input, assessmentTotals);
        List<CalculationResult.PoPsoCalculationResult> poPsoResults =
                poPsoCalculator.compute(input, summary.coAttainments(), policy);

        return new CalculationResult(
                inputHash,
                assessmentTotals,
                attendanceResults,
                studentCoResults,
                summary.coAttainments(),
                summary.averages(),
                warnings,
                runTrace,
                cieSchemeResults,
                poPsoResults);
    }

    private static Object nullSafe(Object value) {
        return value == null ? "null" : value;
    }
}
