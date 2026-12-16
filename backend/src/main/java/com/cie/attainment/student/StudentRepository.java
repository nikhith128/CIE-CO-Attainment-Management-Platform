package com.cie.attainment.student;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code students}. */
public interface StudentRepository {

    Page<Student> findPage(
            UUID institutionId,
            String search,
            UUID departmentId,
            StudentStatus status,
            Pageable pageable);

    Optional<Student> findById(UUID institutionId, UUID id);

    Optional<Student> findByUserId(UUID institutionId, UUID userId);

    Optional<Student> findByUsn(UUID institutionId, String normalizedUsn);

    List<Student> findByUsns(UUID institutionId, Collection<String> normalizedUsns);

    boolean existsByUsn(UUID institutionId, String normalizedUsn);

    void insert(Student student, UUID actorId);

    void update(Student student, UUID actorId);
}
