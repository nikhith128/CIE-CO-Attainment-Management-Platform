package com.cie.attainment.excel;

import com.cie.attainment.jobs.ImportJobStatus;
import java.util.List;
import java.util.UUID;

/** Preview / summary payload returned by roster import and confirm endpoints. */
public record RosterImportPreview(
        UUID importJobId,
        ImportJobStatus status,
        String sheetName,
        int totalRows,
        int readyRows,
        int warningRows,
        int failedRows,
        List<RosterImportIssue> errors,
        List<RosterImportIssue> warnings) {
}
