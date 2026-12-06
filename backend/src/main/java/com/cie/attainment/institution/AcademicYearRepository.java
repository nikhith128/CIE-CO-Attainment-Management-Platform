package com.cie.attainment.institution;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code academic_years}. No authorization or academic rules live here. */
public interface AcademicYearRepository {

    Page<AcademicYear> findPage(UUID institutionId, Pageable pageable);

    Optional<AcademicYear> findById(UUID institutionId, UUID id);

    boolean existsByYearName(UUID institutionId, String yearName);

    void insert(AcademicYear academicYear, UUID actorId);
}
