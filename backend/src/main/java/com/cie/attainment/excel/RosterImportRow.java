package com.cie.attainment.excel;

/** Normalized student row extracted from a roster Excel sheet. */
public record RosterImportRow(
        int rowNumber,
        String usn,
        String fullName,
        String email,
        Integer admissionYear) {
}
