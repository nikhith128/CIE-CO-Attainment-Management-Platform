package com.cie.attainment.course;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code program_specific_outcomes}. */
public interface ProgramSpecificOutcomeRepository {

    Page<ProgramSpecificOutcome> findPage(UUID institutionId, UUID departmentId, Pageable pageable);

    Optional<ProgramSpecificOutcome> findById(UUID institutionId, UUID id);

    boolean existsByCode(UUID departmentId, String code);

    void insert(ProgramSpecificOutcome pso, UUID actorId);

    void update(ProgramSpecificOutcome pso, UUID actorId);
}
