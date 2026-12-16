package com.cie.attainment.configuration;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence for {@code course_assessment_schemes}. */
public interface CourseAssessmentSchemeRepository {

    List<CourseAssessmentScheme> findVisible(UUID institutionId, UUID courseId, String courseType);

    Optional<CourseAssessmentScheme> findById(UUID id);

    Optional<CourseAssessmentScheme> resolveForCourse(UUID institutionId, UUID courseId, String courseType);

    boolean existsActiveConflict(UUID institutionId, UUID courseId, String courseType, UUID excludeId);

    void insert(CourseAssessmentScheme scheme, UUID actorId);

    void update(CourseAssessmentScheme scheme, UUID actorId);
}
