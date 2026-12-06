package com.cie.attainment.course;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code courses}. No authorization or academic rules live here. */
public interface CourseRepository {

    Page<Course> findPage(UUID institutionId, UUID departmentId, Pageable pageable);

    Optional<Course> findById(UUID institutionId, UUID id);

    boolean existsByCode(UUID departmentId, String code);

    void insert(Course course, UUID actorId);

    void update(Course course, UUID actorId);
}
