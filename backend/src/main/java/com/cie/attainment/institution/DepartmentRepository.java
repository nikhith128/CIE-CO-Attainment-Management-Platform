package com.cie.attainment.institution;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code departments}. No authorization or academic rules live here. */
public interface DepartmentRepository {

    Page<Department> findPage(UUID institutionId, Pageable pageable);

    List<Department> findAll(UUID institutionId);

    Optional<Department> findById(UUID institutionId, UUID id);

    boolean existsByCode(UUID institutionId, String code);

    void insert(Department department, UUID actorId);
}
