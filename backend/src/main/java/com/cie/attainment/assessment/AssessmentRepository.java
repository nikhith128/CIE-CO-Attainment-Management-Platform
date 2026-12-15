package com.cie.attainment.assessment;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code assessments}. */
public interface AssessmentRepository {

    Page<Assessment> findByCourse(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            AssessmentStatus status,
            Pageable pageable);

    Optional<Assessment> findById(UUID institutionId, UUID id);

    boolean existsDuplicateName(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            String assessmentName,
            UUID excludeId);

    boolean hasMarks(UUID assessmentId);

    void insert(Assessment assessment, UUID actorId);

    void update(Assessment assessment, UUID actorId);

    void updateStatus(
            UUID id,
            AssessmentStatus status,
            Instant publishedAt,
            Instant lockedAt,
            UUID actorId);

    void softDelete(UUID id, UUID actorId);
}
