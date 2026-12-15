package com.cie.attainment.calculation.engine;

import com.cie.attainment.calculation.engine.CalculationInput.AttendanceInput;
import com.cie.attainment.calculation.engine.CalculationResult.StudentAttendanceResult;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure attendance percentage calculator ({@code ATTENDANCE_PERCENT_V1}).
 *
 * <p>{@code conducted == 0} yields {@code null} percentage (never 0 or division error).</p>
 */
public final class AttendanceCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public List<StudentAttendanceResult> calculate(
            List<AttendanceInput> attendanceInputs, CalculationPolicy policy) {

        List<StudentAttendanceResult> results = new ArrayList<>(attendanceInputs.size());
        attendanceInputs.stream()
                .sorted(Comparator.comparing((AttendanceInput a) -> a.studentId().toString())
                        .thenComparing(a -> a.assessmentId() == null ? "" : a.assessmentId().toString()))
                .forEach(att -> {
                    BigDecimal percent = null;
                    if (att.conductedClasses() > 0) {
                        percent = BigDecimal.valueOf(att.attendedClasses())
                                .multiply(HUNDRED)
                                .divide(
                                        BigDecimal.valueOf(att.conductedClasses()),
                                        policy.scale(),
                                        policy.roundingMode());
                    }
                    results.add(new StudentAttendanceResult(
                            att.studentId(),
                            att.assessmentId(),
                            att.attendedClasses(),
                            att.conductedClasses(),
                            percent));
                });
        return results;
    }
}
