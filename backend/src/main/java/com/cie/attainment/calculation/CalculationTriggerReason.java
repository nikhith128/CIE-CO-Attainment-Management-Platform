package com.cie.attainment.calculation;

/** Trigger reason matching {@code ck_calculation_runs_reason}. */
public enum CalculationTriggerReason {
    MANUAL,
    MARKS_CHANGED,
    MAPPING_CHANGED,
    POLICY_CHANGED,
    SURVEY_CLOSED,
    IMPORT
}
