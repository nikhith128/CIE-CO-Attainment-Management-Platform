package com.cie.attainment.marks;

import java.util.List;
import java.util.UUID;

/** Persistence for {@code attendance}. */
public interface AttendanceRepository {

    List<AttendanceRecord> findByCourseOffering(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID assessmentId);

    long currentRevision(UUID courseId, UUID academicYearId, UUID semesterId, UUID assessmentId);

    void upsert(AttendanceRecord record, UUID actorId);
}
