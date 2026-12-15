package com.cie.attainment.excel;

import com.cie.attainment.jobs.ImportJobStatus;
import java.util.List;
import java.util.UUID;

/** Preview and confirmation response for marks Excel imports. */
public record MarksImportPreview(
        UUID jobId,
        UUID assessmentId,
        ImportJobStatus status,
        String sheetName,
        int totalRows,
        int readyRows,
        int recognizedQuestionColumns,
        int recognizedCells,
        int warningRows,
        int failedRows,
        List<RosterImportIssue> errors,
        List<RosterImportIssue> warnings) {
}
