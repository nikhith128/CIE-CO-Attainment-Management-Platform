package com.cie.attainment.calculation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CalculationResultRepository {

    void insertStudentCoResults(List<StudentCoResultRecord> rows);

    void insertCourseCoAttainments(List<CourseCoAttainmentRecord> rows);

    List<CourseCoAttainmentRecord> findCoAttainmentsByRun(UUID courseId, UUID runId);

    Optional<CourseCoAttainmentRecord> findCoAttainment(UUID courseId, UUID runId, UUID courseOutcomeId);

    List<StudentCoResultRecord> findStudentCoResults(UUID courseId, UUID runId, UUID courseOutcomeId);

    default void insertStudentCieResults(List<StudentCieResultRecord> rows) {
    }

    default List<StudentCieResultRecord> findStudentCieResultsByRun(UUID courseId, UUID runId) {
        return List.of();
    }

    default void insertPoPsoResults(List<PoPsoResultRecord> rows) {
    }

    default List<PoPsoResultRecord> findPoPsoResultsByRun(UUID courseId, UUID runId) {
        return List.of();
    }

    Optional<CourseContext> findCourseContext(UUID courseId);
}
