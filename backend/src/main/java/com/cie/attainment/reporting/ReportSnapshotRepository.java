package com.cie.attainment.reporting;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReportSnapshotRepository {

    Page<ReportSnapshot> findPageByCourse(UUID institutionId, UUID courseId, ReportType reportType, Pageable pageable);

    Optional<ReportSnapshot> findById(UUID institutionId, UUID snapshotId);

    int nextVersion(UUID institutionId, ReportType reportType, UUID courseId, UUID academicYearId, UUID semesterId);

    void insert(ReportSnapshot snapshot, UUID actorId);

    void updateStatus(
            UUID institutionId, UUID snapshotId, ReportSnapshotStatus status, Instant archivedAt, UUID actorId);
}
