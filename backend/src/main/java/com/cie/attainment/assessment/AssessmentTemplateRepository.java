package com.cie.attainment.assessment;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code assessment_config} templates. */
public interface AssessmentTemplateRepository {

    Page<AssessmentTemplate> findVisible(
            UUID institutionId, UUID courseId, String assessmentType, Pageable pageable);

    Optional<AssessmentTemplate> findVisibleById(UUID institutionId, UUID id);

    Optional<AssessmentTemplate> findActiveByName(
            UUID institutionId, UUID courseId, String configName);

    int nextVersionNo(UUID institutionId, UUID courseId, String configName);

    void closePreviousVersion(UUID id, Instant supersededAt, UUID actorId);

    void insert(AssessmentTemplate template, UUID actorId);
}
