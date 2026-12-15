package com.cie.attainment.audit;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Read-only query interface over the append-only {@code audit_logs} table. */
public interface AuditLogRepository {

    Page<AuditLogEntry> findPage(
            UUID institutionId,
            Collection<UUID> allowedDepartmentIds,
            String entityName,
            UUID entityId,
            UUID userId,
            AuditAction actionType,
            Instant from,
            Instant to,
            Pageable pageable);
}
