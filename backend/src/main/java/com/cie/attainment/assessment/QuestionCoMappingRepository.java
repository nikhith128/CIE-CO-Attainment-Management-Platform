package com.cie.attainment.assessment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Append-only versioned persistence for {@code question_co_mapping}. */
public interface QuestionCoMappingRepository {

    List<QuestionCoMapping> findActiveByAssessmentId(UUID assessmentId);

    List<QuestionCoMapping> findActiveByQuestionId(UUID questionId);

    Optional<QuestionCoMapping> findActiveByQuestionAndCo(UUID questionId, UUID courseOutcomeId);

    int maxVersionNo(UUID questionId, UUID courseOutcomeId);

    void closeMapping(UUID id, Instant supersededAt, UUID actorId);

    void insert(QuestionCoMapping mapping, UUID actorId);
}
