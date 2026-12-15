package com.cie.attainment.institution;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code institutions}. */
public interface InstitutionRepository {

    Page<Institution> findPageById(UUID institutionId, Pageable pageable);

    Optional<Institution> findById(UUID institutionId);

    boolean existsByCode(String code);

    void insert(Institution institution, UUID actorId);

    void update(Institution institution, UUID actorId);

    void seedDefaults(UUID institutionId);
}
