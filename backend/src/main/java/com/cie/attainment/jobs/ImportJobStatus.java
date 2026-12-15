package com.cie.attainment.jobs;

/** Import job lifecycle states matching {@code ck_import_jobs_status} in {@code V5__assessments_marks.sql}. */
public enum ImportJobStatus {
    PENDING,
    VALIDATING,
    PREVIEW,
    CONFIRMED,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED;

    public boolean isCancellable() {
        return this == PENDING || this == PREVIEW;
    }
}
