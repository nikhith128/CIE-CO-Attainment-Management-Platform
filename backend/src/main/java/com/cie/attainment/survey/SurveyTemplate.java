package com.cie.attainment.survey;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Domain record for {@code survey_templates} ({@code V4}). */
public record SurveyTemplate(
        UUID id,
        UUID institutionId,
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
        Instant updatedAt) {
}
