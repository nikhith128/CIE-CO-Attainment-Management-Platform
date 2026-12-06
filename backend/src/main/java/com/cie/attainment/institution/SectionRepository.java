package com.cie.attainment.institution;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code sections}. No authorization or academic rules live here. */
public interface SectionRepository {

    Page<Section> findPage(
            UUID institutionId,
            UUID departmentId,
            UUID academicYearId,
            UUID semesterId,
            Pageable pageable);

    Optional<Section> findById(UUID institutionId, UUID id);

    boolean exists(UUID departmentId, UUID academicYearId, UUID semesterId, String name);

    void insert(Section section, UUID actorId);
}
