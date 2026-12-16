package com.cie.attainment.configuration.web.dto;

import com.cie.attainment.configuration.CourseAssessmentScheme;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CourseAssessmentSchemeResponse(
        UUID id,
        UUID institutionId,
        UUID courseId,
        String courseType,
        String schemeName,
        BigDecimal maxTotalMarks,
        BigDecimal minTotalMarks,
        List<Map<String, Object>> components,
        boolean active,
        boolean systemDefault,
        Instant createdAt,
        Instant updatedAt) {

    public static CourseAssessmentSchemeResponse from(CourseAssessmentScheme s) {
        return new CourseAssessmentSchemeResponse(
                s.id(),
                s.institutionId(),
                s.courseId(),
                s.courseType(),
                s.schemeName(),
                s.maxTotalMarks(),
                s.minTotalMarks(),
                s.components(),
                s.active(),
                s.institutionId() == null,
                s.createdAt(),
                s.updatedAt());
    }
}
