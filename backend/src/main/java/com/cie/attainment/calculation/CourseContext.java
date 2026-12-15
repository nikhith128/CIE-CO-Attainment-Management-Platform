package com.cie.attainment.calculation;

import java.util.UUID;

public record CourseContext(
        UUID courseId,
        UUID departmentId,
        UUID institutionId,
        UUID academicYearId,
        UUID semesterId) {
}
