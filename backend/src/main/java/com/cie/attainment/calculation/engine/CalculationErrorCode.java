package com.cie.attainment.calculation.engine;

/**
 * Stable calculation engine error codes mapped from {@link CalculationException} in the
 * application layer without leaking Spring/HTTP dependencies into the pure calculation module.
 */
public enum CalculationErrorCode {
    CALCULATION_POLICY_INVALID,
    CALCULATION_FAILED,
    ATTENDANCE_INVALID_COUNT,
    MARKS_EXCEEDS_MAX,
    MARKS_NEGATIVE,
    MARKS_INVALID_STATUS,
    CO_NOT_IN_COURSE,
    CHOICE_GROUP_INVALID,
    MAPPING_INCOMPLETE
}
