package com.cie.attainment.survey.web.dto;

import com.cie.attainment.survey.SurveyQuestion;
import com.cie.attainment.survey.SurveyQuestionType;
import java.util.List;
import java.util.UUID;

public record SurveyQuestionResponse(
        UUID id,
        int sequenceNo,
        String questionText,
        SurveyQuestionType questionType,
        UUID courseOutcomeId,
        List<String> options,
        boolean required,
        List<Integer> countedRatingValues,
        boolean includeInAttainment) {

    public static SurveyQuestionResponse from(SurveyQuestion q) {
        return new SurveyQuestionResponse(
                q.id(), q.sequenceNo(), q.questionText(), q.questionType(), q.courseOutcomeId(),
                q.options(), q.required(), q.countedRatingValues(), q.includeInAttainment());
    }
}
