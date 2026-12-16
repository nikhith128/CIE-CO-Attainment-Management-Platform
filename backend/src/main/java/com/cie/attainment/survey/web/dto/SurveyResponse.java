package com.cie.attainment.survey.web.dto;

import com.cie.attainment.survey.SurveyAnonymityMode;
import com.cie.attainment.survey.SurveyService.SurveyDetails;
import com.cie.attainment.survey.SurveyStatus;
import com.cie.attainment.survey.SurveyTemplate;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record SurveyResponse(
        UUID id,
        UUID parentTemplateId,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID sectionId,
        String name,
        String description,
        int versionNo,
        SurveyStatus status,
        SurveyAnonymityMode anonymityMode,
        List<Map<String, Object>> ratingScale,
        Instant opensAt,
        Instant closesAt,
        boolean isDefault,
        Instant createdAt,
        Instant updatedAt,
        List<SurveyQuestionResponse> questions) {

    public static SurveyResponse from(SurveyTemplate t) {
        return from(t, List.of());
    }

    public static SurveyResponse from(SurveyDetails d) {
        return from(d.template(), d.questions().stream().map(SurveyQuestionResponse::from).toList());
    }

    private static SurveyResponse from(SurveyTemplate t, List<SurveyQuestionResponse> questions) {
        return new SurveyResponse(
                t.id(), t.parentTemplateId(), t.courseId(), t.academicYearId(), t.semesterId(),
                t.sectionId(), t.name(), t.description(), t.versionNo(), t.status(),
                t.anonymityMode(), t.ratingScale(), t.opensAt(), t.closesAt(),
                t.isDefault(), t.createdAt(), t.updatedAt(), questions);
    }
}
