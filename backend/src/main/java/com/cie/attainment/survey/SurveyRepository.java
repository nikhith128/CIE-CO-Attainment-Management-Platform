package com.cie.attainment.survey;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface SurveyRepository {

    List<SurveyTemplate> findInstitutionTemplates(UUID institutionId);

    List<SurveyTemplate> findCourseSurveys(UUID institutionId, UUID courseId);

    Optional<SurveyTemplate> findById(UUID institutionId, UUID surveyId);

    List<SurveyQuestion> findQuestions(UUID templateId);

    void insertTemplate(SurveyTemplate template, UUID actorId);

    void updateTemplate(SurveyTemplate template, UUID actorId);

    void softDeleteQuestions(UUID templateId, UUID actorId);

    void insertQuestions(List<SurveyQuestion> questions, UUID actorId);

    boolean hasRespondentSubmitted(UUID templateId, UUID studentId);

    void insertRespondent(UUID id, UUID templateId, UUID studentId, Instant submittedAt, UUID actorId);

    void insertResponses(List<SurveyResponseAnswer> answers, UUID actorId);

    List<SurveyResponseAnswer> findNamedStudentResponses(UUID templateId, UUID studentId);

    long countRespondents(UUID templateId);

    /** Returns map of questionId -> map of ratingValue (0..4) -> count. */
    Map<UUID, Map<Integer, Long>> countRatingDistribution(UUID templateId);
}
