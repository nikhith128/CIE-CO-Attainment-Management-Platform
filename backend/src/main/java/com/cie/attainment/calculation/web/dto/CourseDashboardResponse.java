package com.cie.attainment.calculation.web.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CourseDashboardResponse(
        UUID courseId,
        UUID calculationRunId,
        List<CourseCoAttainmentResponse> outcomes,
        BigDecimal averageDirectAttainment,
        BigDecimal averageFinalAttainment,
        long cosBelowTarget) {
}
