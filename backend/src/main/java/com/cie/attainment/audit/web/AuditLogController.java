package com.cie.attainment.audit.web;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditQueryService;
import com.cie.attainment.audit.web.dto.AuditLogResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Audit trail search endpoints (FR-AUDIT-002). */
@RestController
@RequestMapping(path = "/api/audit-logs", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Audit", description = "Immutable audit trail queries")
public class AuditLogController {

    private static final Set<String> SORTABLE =
            Set.of("id", "occurredAt", "entityName", "actionType");

    private final AuditQueryService auditQuery;
    private final ObjectMapper objectMapper;

    public AuditLogController(AuditQueryService auditQuery, ObjectMapper objectMapper) {
        this.auditQuery = auditQuery;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('audit:read:institution', 'audit:read:department')")
    @Operation(summary = "Query audit trail entries within authorized scope")
    public PageResponse<AuditLogResponse> list(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) String entityName,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) AuditAction actionType,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        return PageResponse.from(
                auditQuery.search(
                                departmentId, entityName, entityId, userId, actionType, from, to, pageable)
                        .map(entry -> AuditLogResponse.from(entry, objectMapper)));
    }
}
