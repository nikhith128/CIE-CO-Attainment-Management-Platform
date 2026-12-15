package com.cie.attainment.calculation;

/** Run status matching {@code ck_calculation_runs_status}. */
public enum CalculationRunStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    STALE,
    SUPERSEDED;

    public boolean isInFlight() {
        return this == QUEUED || this == RUNNING;
    }

    public boolean isReadableResult() {
        return this == SUCCEEDED || this == STALE || this == SUPERSEDED;
    }
}
