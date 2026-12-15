package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.AssessmentService.CoMappingCoverage;
import com.cie.attainment.assessment.AssessmentService.CoMappingSaveResult;
import java.util.List;
import java.util.UUID;

/** Response view for active question-to-CO mappings and CO coverage metrics. */
public record AssessmentCoMappingsResponse(
        UUID assessmentId,
        List<QuestionCoMappingResponse> mappings,
        CoMappingCoverage coverage,
        boolean calculationStale) {

    public static AssessmentCoMappingsResponse from(CoMappingSaveResult result) {
        return new AssessmentCoMappingsResponse(
                result.assessmentId(),
                result.mappings().stream().map(QuestionCoMappingResponse::from).toList(),
                result.coverage(),
                result.calculationStale());
    }
}
