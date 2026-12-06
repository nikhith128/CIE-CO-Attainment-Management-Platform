package com.cie.attainment.course.web.dto;

import com.cie.attainment.course.Course;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Course representation returned by the setup endpoints. */
public record CourseResponse(
        UUID id,
        UUID departmentId,
        String code,
        String title,
        BigDecimal credits,
        String courseType,
        Integer expectedCoCount,
        Instant createdAt,
        Instant updatedAt) {

    public static CourseResponse from(Course course) {
        return new CourseResponse(
                course.id(),
                course.departmentId(),
                course.code(),
                course.title(),
                course.credits(),
                course.courseType(),
                course.expectedCoCount(),
                course.createdAt(),
                course.updatedAt());
    }
}
