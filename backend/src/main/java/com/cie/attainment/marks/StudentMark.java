package com.cie.attainment.marks;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Cell-level student mark row from {@code student_marks}. */
public record StudentMark(
        UUID id,
        UUID studentId,
        UUID assessmentId,
        UUID questionId,
        BigDecimal obtainedMarks,
        BigDecimal maxMarks,
        MarkStatus markStatus,
        EntrySource entrySource,
        UUID importJobId,
        String remarks,
        Instant createdAt,
        Instant updatedAt) {
}
