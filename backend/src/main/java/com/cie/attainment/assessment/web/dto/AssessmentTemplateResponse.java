package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentTemplate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Response view of an {@code assessment_config} template. */
public record AssessmentTemplateResponse(
        UUID id,
        UUID institutionId,
        UUID courseId,
        String configName,
        String assessmentType,
        AssessmentCategory assessmentCategory,
        int versionNo,
        BigDecimal maxMarks,
        BigDecimal weightage,
        JsonNode structure,
        LocalDate effectiveFrom,
        Instant supersededAt,
        Instant createdAt,
        Instant updatedAt) {

    public static AssessmentTemplateResponse from(
            AssessmentTemplate template, ObjectMapper objectMapper) {
        JsonNode structureNode;
        try {
            structureNode = objectMapper.readTree(
                    template.structureJson() == null ? "{}" : template.structureJson());
        } catch (Exception ex) {
            structureNode = objectMapper.createObjectNode();
        }
        return new AssessmentTemplateResponse(
                template.id(),
                template.institutionId(),
                template.courseId(),
                template.configName(),
                template.assessmentType(),
                template.assessmentCategory(),
                template.versionNo(),
                template.maxMarks(),
                template.weightage(),
                structureNode,
                template.effectiveFrom(),
                template.supersededAt(),
                template.createdAt(),
                template.updatedAt());
    }
}
