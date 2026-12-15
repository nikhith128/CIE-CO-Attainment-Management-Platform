package com.cie.attainment.calculation;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Persistence for {@code calculation_runs}. Enforces immutable history and single-current-run
 * supersession via {@code V13__calculation_runs.sql}.
 */
public interface CalculationRunRepository {

    Page<CalculationRun> findPageByCourse(UUID courseId, Pageable pageable);

    Optional<CalculationRun> findById(UUID courseId, UUID runId);

    Optional<CalculationRun> findCurrentOrLatestUsable(UUID courseId);

    Optional<CalculationRun> findCurrentSucceeded(UUID courseId);

    boolean existsActiveRun(UUID courseId);

    List<UUID> findDistinctCourseIdsForInstitution(UUID institutionId);

    void insertQueued(CalculationRun run, UUID actorId);

    void markRunning(UUID runId, Instant startedAt, UUID actorId);

    void supersedeCurrentSucceeded(UUID courseId, UUID actorId);

    void markSucceeded(
            UUID runId,
            Instant completedAt,
            Map<String, Object> traceJson,
            UUID actorId);

    void markFailed(
            UUID runId,
            String errorCode,
            String errorMessage,
            Instant completedAt,
            UUID actorId);

    int markCourseRunsStale(UUID courseId, UUID actorId);
}
