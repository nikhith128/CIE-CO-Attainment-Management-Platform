package com.cie.attainment.course;

import java.time.Instant;
import java.util.UUID;

/** Append-only versioned CO-to-PO/PSO mapping row from {@code co_po_mappings}. */
public record CoPoMapping(
        UUID id,
        UUID courseOutcomeId,
        String coCode,
        UUID programOutcomeId,
        String poCode,
        UUID programSpecificOutcomeId,
        String psoCode,
        int strength,
        int versionNo,
        UUID supersedesId,
        Instant effectiveFrom,
        Instant supersededAt,
        String changeReason,
        Instant createdAt,
        Instant updatedAt) {
}
