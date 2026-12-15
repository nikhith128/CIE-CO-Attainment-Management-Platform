package com.cie.attainment.calculation;

import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationPolicy;
import java.util.List;
import java.util.UUID;

public interface CalculationInputLoader {

    /**
     * Loads calculation input for a course from persisted Phase B data.
     * Returns empty lists when no data exists; validator/engine will fail-closed as needed.
     */
    CalculationInput load(UUID courseId, UUID institutionId);

    List<CalculationInput.StudentInput> loadStudents(UUID courseId, UUID academicYearId, UUID semesterId);
}
