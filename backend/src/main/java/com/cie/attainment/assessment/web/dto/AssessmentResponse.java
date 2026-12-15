package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Summary representation of an {@link Assessment}. */
public record AssessmentResponse(
        UUID id,
        UUID courseId,
        UUID departmentId,
        UUID academicYearId,
        UUID semesterId,
        UUID sectionId,
        UUID configId,
        UUID parentAssessmentId,
        String assessmentType,
        AssessmentCategory assessmentCategory,
        String assessmentName,
        String componentLabel,
        LocalDate assessmentDate,
        AssessmentStatus status,
        BigDecimal maxMarks,
        BigDecimal weightage,
        JsonNode choiceRule,
        Instant lockedAt,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static AssessmentResponse from(Assessment assessment, ObjectMapper objectMapper) {
        JsonNode ruleNode;
        try {
            ruleNode = objectMapper.readTree(
                    assessment.choiceRuleJson() == null ? "{}" : assessment.choiceRuleJson());
        } catch (Exception ex) {
            ruleNode = objectMapper.createObjectNode();
        }
        return new AssessmentResponse(
                assessment.id(),
                assessment.courseId(),
                assessment.departmentId(),
                assessment.academicYearId(),
                assessment.semesterId(),
                assessment.sectionId(),
                assessment.configId(),
                assessment.parentAssessmentId(),
                assessment.assessmentType(),
                assessment.assessmentCategory(),
                assessment.assessmentName(),
                assessment.componentLabel(),
                assessment.assessmentDate(),
                assessment.status(),
                assessment.maxMarks(),
                assessment.weightage(),
                ruleNode,
                assessment.lockedAt(),
                assessment.publishedAt(),
                assessment.createdAt(),
                assessment.updatedAt());
    }
}
