package com.cie.attainment.course;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code program_outcomes}. */
public interface ProgramOutcomeRepository {

    Page<ProgramOutcome> findPage(UUID institutionId, Pageable pageable);

    Optional<ProgramOutcome> findById(UUID institutionId, UUID id);

    boolean existsByCode(UUID institutionId, String code);

    void insert(ProgramOutcome po, UUID actorId);

    void update(ProgramOutcome po, UUID actorId);
}
