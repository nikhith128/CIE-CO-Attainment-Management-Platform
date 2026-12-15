package com.cie.attainment.calculation;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalculationRunService {

    private final CalculationRunRepository runs;
    private final CourseRepository courses;
    private final AuthorizationService authorization;

    public CalculationRunService(
            CalculationRunRepository runs,
            CourseRepository courses,
            AuthorizationService authorization) {
        this.runs = runs;
        this.courses = courses;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true)
    public Page<CalculationRun> list(UUID courseId, Pageable pageable) {
        Course course = requireReadableCourse(courseId);
        return runs.findPageByCourse(course.id(), pageable);
    }

    @Transactional(readOnly = true)
    public CalculationRun get(UUID courseId, UUID runId) {
        Course course = requireReadableCourse(courseId);
        return runs.findById(course.id(), runId)
                .orElseThrow(() -> new NotFoundException("Calculation run", runId));
    }

    private Course requireReadableCourse(UUID courseId) {
        if (courseId == null) {
            throw new NotFoundException("Course", null);
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.CALCULATION_READ, course.id(), course.departmentId());
        return course;
    }
}
