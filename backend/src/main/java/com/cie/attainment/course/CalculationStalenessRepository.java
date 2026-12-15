package com.cie.attainment.course;

import java.util.UUID;

/**
 * Flags existing completed calculation runs for a course as {@code STALE} whenever underlying
 * marks, assessment structures, or mappings change (does not recalculate attainment).
 */
public interface CalculationStalenessRepository {

    int markCourseRunsStale(UUID courseId, UUID actorId);
}
