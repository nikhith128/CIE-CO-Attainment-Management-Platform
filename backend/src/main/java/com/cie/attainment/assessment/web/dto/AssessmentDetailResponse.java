package com.cie.attainment.assessment.web.dto;

import com.cie.attainment.assessment.AssessmentService.AssessmentDetail;
import com.cie.attainment.assessment.AssessmentService.CoMappingCoverage;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;

/** Full detail representation of an assessment including choice groups, questions, and mappings. */
public record AssessmentDetailResponse(
        AssessmentResponse assessment,
        List<ChoiceGroupResponse> choiceGroups,
        List<AssessmentQuestionResponse> questions,
        List<QuestionCoMappingResponse> coMappings,
        CoMappingCoverage coverage) {

    public static AssessmentDetailResponse from(
            AssessmentDetail detail, ObjectMapper objectMapper) {
        return new AssessmentDetailResponse(
                AssessmentResponse.from(detail.assessment(), objectMapper),
                detail.choiceGroups().stream()
                        .map(g -> ChoiceGroupResponse.from(g, objectMapper))
                        .toList(),
                detail.questions().stream().map(AssessmentQuestionResponse::from).toList(),
                detail.coMappings().stream().map(QuestionCoMappingResponse::from).toList(),
                detail.coverage());
    }
}
