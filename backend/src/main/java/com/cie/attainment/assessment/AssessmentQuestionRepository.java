package com.cie.attainment.assessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence for {@code assessment_questions}. */
public interface AssessmentQuestionRepository {

    List<AssessmentQuestion> findByAssessmentId(UUID assessmentId);

    Optional<AssessmentQuestion> findByIdAndAssessmentId(UUID id, UUID assessmentId);

    boolean existsSequenceConflict(UUID assessmentId, int sequenceNo, UUID excludeId);

    boolean existsLabelConflict(UUID assessmentId, String questionLabel, UUID excludeId);

    boolean hasMarks(UUID assessmentId, UUID questionId);

    void insert(AssessmentQuestion question, UUID actorId);

    void update(AssessmentQuestion question, UUID actorId);

    void softDelete(UUID id, UUID assessmentId, UUID actorId);
}
