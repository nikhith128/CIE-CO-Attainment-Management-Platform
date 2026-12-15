package com.cie.attainment.course;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Append-only versioned persistence for {@code co_po_mappings}. */
public interface CoPoMappingRepository {

    List<CoPoMapping> findActiveByCourse(UUID institutionId, UUID courseId);

    List<CoPoMapping> findHistoryByCourse(UUID institutionId, UUID courseId);

    int maxVersionNo(UUID courseOutcomeId, UUID targetOutcomeId);

    void closeMapping(UUID id, Instant supersededAt, UUID actorId);

    void insert(CoPoMapping mapping, UUID actorId);
}
