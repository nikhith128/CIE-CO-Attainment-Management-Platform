package com.cie.attainment.course;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code course_outcomes}. No authorization or business rules live here. */
public interface CourseOutcomeRepository {

    Page<CourseOutcome> findPage(UUID institutionId, UUID courseId, Pageable pageable);

    List<CourseOutcome> findAllByCourse(UUID institutionId, UUID courseId);

    Optional<CourseOutcome> findById(UUID institutionId, UUID id);

    int maxCoNumber(UUID courseId);

    boolean existsByCode(UUID courseId, String coCode);

    boolean existsByNumber(UUID courseId, int coNumber);

    void insert(CourseOutcome outcome, UUID actorId);

    void updateOrderAndCode(UUID id, int coNumber, String coCode, UUID actorId);

    void updateCodeOnly(UUID id, String coCode, UUID actorId);

    void updateNumberOnly(UUID id, int coNumber, UUID actorId);
}
