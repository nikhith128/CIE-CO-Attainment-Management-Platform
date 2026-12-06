package com.cie.attainment.institution;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code semesters}. No authorization or academic rules live here. */
public interface SemesterRepository {

    Page<Semester> findPage(UUID institutionId, UUID academicYearId, Pageable pageable);

    Optional<Semester> findById(UUID institutionId, UUID id);

    boolean existsByNumber(UUID academicYearId, int semesterNumber);

    void insert(Semester semester, UUID actorId);
}
