package com.cie.attainment.assessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence for {@code question_choice_groups}. */
public interface QuestionChoiceGroupRepository {

    List<QuestionChoiceGroup> findByAssessmentId(UUID assessmentId);

    Optional<QuestionChoiceGroup> findByIdAndAssessmentId(UUID id, UUID assessmentId);

    boolean isReferencedByActiveQuestion(UUID assessmentId, UUID groupId);

    void insert(QuestionChoiceGroup group, UUID actorId);

    void update(QuestionChoiceGroup group, UUID actorId);

    void softDelete(UUID id, UUID assessmentId, UUID actorId);
}
