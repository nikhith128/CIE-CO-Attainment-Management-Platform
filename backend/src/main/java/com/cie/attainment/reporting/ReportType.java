package com.cie.attainment.reporting;

/** Report types matching {@code ck_report_snapshots_type} and {@code ck_export_jobs_type}. */
public enum ReportType {
    INDIVIDUAL_STUDENT,
    ASSESSMENT_MARK_SHEET,
    CIE_SUMMARY,
    CO_ATTAINMENT_MATRIX,
    CO_ATTAINMENT_SUMMARY,
    PO_PSO_ATTAINMENT,
    SURVEY_SUMMARY,
    ACTION_PLAN,
    COURSE_OVERVIEW,
    OTHER;

    public boolean isSupportedInCurrentPhase() {
        return this == CO_ATTAINMENT_SUMMARY
                || this == CO_ATTAINMENT_MATRIX
                || this == CIE_SUMMARY
                || this == COURSE_OVERVIEW;
    }
}
