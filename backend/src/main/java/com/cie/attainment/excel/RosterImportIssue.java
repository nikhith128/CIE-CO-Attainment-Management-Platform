package com.cie.attainment.excel;

/** Row-level error or warning found during roster workbook validation. */
public record RosterImportIssue(
        int row,
        String column,
        String code,
        String message) {
}
