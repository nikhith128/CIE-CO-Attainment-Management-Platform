package com.cie.attainment.jobs;

/** Import job types matching {@code ck_import_jobs_type} in {@code V5__assessments_marks.sql}. */
public enum ImportJobType {
    ROSTER,
    CIE_MARKS,
    WORKBOOK,
    CO_MAPPING,
    CO_PO_MAPPING,
    SURVEY,
    ATTENDANCE,
    OTHER
}
